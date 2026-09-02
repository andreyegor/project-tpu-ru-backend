package ru.tpu.project.core.service.timesheet

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all.*
import scala.math.Ordered.orderingToOrdered

import java.time.Clock
import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.project.ProjectOverrideRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.algebra.repository.score.StudentWalletRepository
import ru.tpu.project.core.algebra.repository.sprint.SprintRepository
import ru.tpu.project.core.algebra.repository.sprint.SprintStudentHoursRepository
import ru.tpu.project.core.algebra.repository.user.UserRepository
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.sprint.GradingState
import ru.tpu.project.core.domain.project.sprint.ProjectOverride
import ru.tpu.project.core.domain.project.sprint.SprintId
import ru.tpu.project.core.domain.project.sprint.WeekNumber
import ru.tpu.project.core.domain.project.sprint.dto.*
import ru.tpu.project.core.domain.score.ScoreAmount
import ru.tpu.project.core.domain.score.ScoreTransaction
import ru.tpu.project.core.domain.score.TransactionId
import ru.tpu.project.core.domain.score.TransactionType
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.admin.Admin

trait TimesheetService[F[_]]:
  def getGradingStatus(
    projectId: ProjectId,
    sprintId: SprintId,
    currentUserId: UserId
  ): EitherT[F, AppError, SprintGradingStatusResponse]

  def submitSprintHours(
    projectId: ProjectId,
    sprintId: SprintId,
    payload: SubmitSprintHoursPayload,
    currentUserId: UserId
  ): EitherT[F, AppError, Unit]

  def unblockProject(
    projectId: ProjectId,
    adminUserId: UserId
  ): EitherT[F, AppError, Unit]

object TimesheetService:

  def impl[F[_]: Async](
    projectRepo: ProjectRepository[F],
    sprintRepo: SprintRepository[F],
    hoursRepo: SprintStudentHoursRepository[F],
    walletRepo: StudentWalletRepository[F],
    overrideRepo: ProjectOverrideRepository[F],
    userRepo: UserRepository[F],
    clock: Clock = Clock.systemUTC()
  ): TimesheetService[F] = new TimesheetService[F]:

    override def getGradingStatus(
      projectId: ProjectId,
      sprintId: SprintId,
      currentUserId: UserId
    ): EitherT[F, AppError, SprintGradingStatusResponse] =
      for {
        currentUser <- userRepo.find(currentUserId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("USER_NOT_FOUND", s"User $currentUserId not found"): AppError)
        }

        project <- projectRepo.find(projectId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("PROJECT_NOT_FOUND", s"Project $projectId not found"): AppError)
        }

        sprint <- sprintRepo.find(sprintId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("SPRINT_NOT_FOUND", s"Sprint $sprintId not found"): AppError)
        }

        activeStudentIds <- hoursRepo.findActiveStudentIds(projectId).leftWiden[AppError]
        activeUsers <- userRepo.findMany(activeStudentIds).leftWiden[AppError]
        hoursList <- hoursRepo.findHoursForSprint(sprintId, projectId)

        nowInstant = clock.instant()
        nowDate = LocalDate.ofInstant(nowInstant, clock.getZone)

        hasUngradedPast <- hoursRepo.hasUngradedPastSprints(projectId, activeStudentIds, nowDate).leftWiden[AppError]
        isOverrideActive <- overrideRepo.isOverrideActive(projectId, nowInstant).leftWiden[AppError]

        isBlocked = hasUngradedPast && !isOverrideActive

        hoursMap = hoursList.map { case (uId, wNum, h) => ((uId, wNum.value), h) }.toMap

        w1Thursday = sprint.startDate.plusDays(3)
        w1End = sprint.startDate.plusDays(6)
        w2Thursday = sprint.startDate.plusDays(10)
        sprintEnd = sprint.endDate

        studentStatuses = activeUsers.map { user =>
          val w1Hours = hoursMap.get((user.userId, 1))
          val w2Hours = hoursMap.get((user.userId, 2))

          val w1State = calculateStudentWeekState(1, w1Hours.isDefined, nowDate, w1Thursday, w1End, w2Thursday, sprintEnd)
          val w2State = calculateStudentWeekState(2, w2Hours.isDefined, nowDate, w1Thursday, w1End, w2Thursday, sprintEnd)

          StudentGradingStatus(
            studentId = user.userId,
            studentName = s"${user.meta.lastName} ${user.meta.firstName}",
            weeks = List(
              WeekGradingStatus(WeekNumber.First, w1Hours, w1State),
              WeekGradingStatus(WeekNumber.Second, w2Hours, w2State)
            )
          )
        }

        overallState =
          if isBlocked then GradingState.BlockedOverdue
          else deriveOverallState(studentStatuses.flatMap(_.weeks.map(_.state)))

        isMentorOrAdmin = project.ownerId == currentUser.userId || currentUser.roles.exists(_.typeMeta == Admin)
        filteredStudents =
          if isMentorOrAdmin then studentStatuses
          else studentStatuses.filter(_.studentId == currentUser.userId)

      } yield SprintGradingStatusResponse(sprintId, overallState, filteredStudents)

    override def submitSprintHours(
      projectId: ProjectId,
      sprintId: SprintId,
      payload: SubmitSprintHoursPayload,
      currentUserId: UserId
    ): EitherT[F, AppError, Unit] =
      for {
        currentUser <- userRepo.find(currentUserId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("USER_NOT_FOUND", s"User $currentUserId not found"): AppError)
        }

        project <- projectRepo.find(projectId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("PROJECT_NOT_FOUND", s"Project $projectId not found"): AppError)
        }

        sprint <- sprintRepo.find(sprintId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("SPRINT_NOT_FOUND", s"Sprint $sprintId not found"): AppError)
        }

        // Check mentor/admin permissions
        _ <- EitherT.cond[F](
          project.ownerId == currentUser.userId || currentUser.roles.exists(_.typeMeta == Admin),
          (),
          AccessError.Forbidden("FORBIDDEN", "Only project owner or admin can grade sprint hours"): AppError
        )

        nowInstant = clock.instant()
        nowDate = LocalDate.ofInstant(nowInstant, clock.getZone)

        isOverrideActive <- overrideRepo.isOverrideActive(projectId, nowInstant).leftWiden[AppError]

        // Check if sprint is closed and no active override
        _ <- EitherT.cond[F](
          nowDate <= sprint.endDate || isOverrideActive,
          (),
          AccessError.Forbidden("SPRINT_CLOSED", "Спринт завершен. Проставление часов заблокировано. Запросите разблокировку у администратора"): AppError
        )

        activeStudentIds <- hoursRepo.findActiveStudentIds(projectId).leftWiden[AppError]

        // Fail-Fast project blocking check
        hasUngradedPast <- hoursRepo.hasUngradedPastSprints(projectId, activeStudentIds, nowDate).leftWiden[AppError]
        _ <- EitherT.cond[F](
          !hasUngradedPast || isOverrideActive,
          (),
          AccessError.Forbidden("PROJECT_BLOCKED", "Проект заблокирован из-за задолженностей по прошедшим спринтам"): AppError
        )

        // Process each record and update wallet on positive delta
        _ <- payload.records.traverse_ { rec =>
          for {
            prevHours <- hoursRepo.upsertHours(sprintId, projectId, rec.studentId, rec.weekNumber, rec.hours).leftWiden[AppError]
            delta = rec.hours.value - prevHours.map(_.value).getOrElse(0)
            _ <- if delta > 0 then
              for {
                earnedAmount <- EitherT.fromEither[F](ScoreAmount.fromInt(delta)).leftMap(err => AccessError.Forbidden("INVALID_SCORE", err.msg): AppError)
                wallet <- walletRepo.findWallet(rec.studentId).leftWiden[AppError]
                updatedWallet = wallet.addEarnedHours(earnedAmount)
                _ <- walletRepo.saveWallet(rec.studentId, updatedWallet).leftWiden[AppError]
                tx = ScoreTransaction(
                  id = TransactionId.random,
                  studentId = rec.studentId,
                  amount = earnedAmount,
                  isCredit = true,
                  transactionType = TransactionType.EarnedFromSprint(sprintId, projectId, rec.weekNumber),
                  createdAt = nowInstant
                )
                _ <- walletRepo.addTransaction(tx).leftWiden[AppError]
              } yield ()
            else EitherT.rightT[F, AppError](())
          } yield ()
        }

      } yield ()

    override def unblockProject(
      projectId: ProjectId,
      adminUserId: UserId
    ): EitherT[F, AppError, Unit] =
      for {
        adminUser <- userRepo.find(adminUserId).leftWiden[AppError].flatMap { opt =>
          EitherT.fromOption[F](opt, RepositoryError.NotFound("USER_NOT_FOUND", s"User $adminUserId not found"): AppError)
        }

        _ <- EitherT.fromOption[F](
          adminUser.roles.find(_.typeMeta == Admin),
          AccessError.Forbidden("FORBIDDEN", "Only admin can unblock projects"): AppError
        )

        nowInstant = clock.instant()
        allowedUntil = nowInstant.plus(java.time.Duration.ofDays(14))

        overrideObj = ProjectOverride(
          projectId = projectId,
          allowedUntil = allowedUntil,
          adminId = adminUser.userId,
          createdAt = nowInstant
        )

        _ <- overrideRepo.saveOverride(overrideObj).leftWiden[AppError]
      } yield ()

    private def calculateStudentWeekState(
      weekNumber: Int,
      hasHours: Boolean,
      nowDate: LocalDate,
      w1Thursday: LocalDate,
      w1End: LocalDate,
      w2Thursday: LocalDate,
      sprintEnd: LocalDate
    ): GradingState =
      if hasHours then GradingState.Closed
      else if weekNumber == 1 then
        if nowDate < w1Thursday then GradingState.LockedBeforeMidweek
        else if nowDate <= w1End then GradingState.Open
        else if nowDate < w2Thursday then GradingState.WarningNeedsGrading
        else if nowDate <= sprintEnd then GradingState.DangerNeedsGrading
        else GradingState.BlockedOverdue
      else
        if nowDate < w2Thursday then GradingState.LockedBeforeMidweek
        else if nowDate <= sprintEnd then GradingState.Open
        else GradingState.BlockedOverdue

    private def deriveOverallState(states: List[GradingState]): GradingState =
      if states.contains(GradingState.BlockedOverdue) then GradingState.BlockedOverdue
      else if states.contains(GradingState.DangerNeedsGrading) then GradingState.DangerNeedsGrading
      else if states.contains(GradingState.WarningNeedsGrading) then GradingState.WarningNeedsGrading
      else if states.contains(GradingState.Open) then GradingState.Open
      else if states.forall(_ == GradingState.Closed) then GradingState.Closed
      else GradingState.LockedBeforeMidweek
