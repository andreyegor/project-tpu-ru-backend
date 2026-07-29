package ru.tpu.project.core.service.sprint

import cats.data.EitherT
import cats.effect.Sync
import cats.syntax.all.*

import java.time.LocalDate
import java.time.ZoneId

import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.algebra.repository.sprint.SprintRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId

trait SprintService[F[_]]:
  def getCurrentSprints: EitherT[F, AppError, List[SprintResponse]]
  def getSprintsByMonth(yearOpt: Option[Int], monthOpt: Option[Int]): EitherT[F, AppError, List[SprintResponse]]
  def getSprintsByProject(projectId: ProjectId): EitherT[F, AppError, List[SprintResponse]]

object SprintService:
  def impl[F[_]: Sync](
    projectRepo: ProjectRepository[F],
    sprintRepo: SprintRepository[F]
  ): SprintService[F] =
    new SprintService[F]:

      override def getCurrentSprints: EitherT[F, AppError, List[SprintResponse]] =
        for {
          today <- EitherT.rightT[F, AppError](LocalDate.now())
          sprints <- sprintRepo.findCurrentSprints(today).leftWiden[AppError]
        } yield sprints.map(s => SprintResponse.fromSprint(s, isCurrent = true))

      override def getSprintsByMonth(
        yearOpt: Option[Int],
        monthOpt: Option[Int]
      ): EitherT[F, AppError, List[SprintResponse]] =
        for {
          today <- EitherT.rightT[F, AppError](LocalDate.now())

          year <- EitherT.fromEither[F](yearOpt match {
            case Some(y) if y <= 0 => Left(ValidationError.Invalid("INVALID_YEAR", "Year must be a positive integer"))
            case Some(y) => Right(y)
            case None => Right(today.getYear)
          })

          month <- EitherT.fromEither[F](monthOpt match {
            case Some(m) if m < 1 || m > 12 => Left(ValidationError.Invalid("INVALID_MONTH", "Month must be between 1 and 12"))
            case Some(m) => Right(m)
            case None => Right(today.getMonthValue)
          })

          sprints <- sprintRepo.findByMonth(year, month).leftWiden[AppError]

        } yield
          sprints.map { s =>
            val isCurrent = !today.isBefore(s.startDate) && !today.isAfter(s.endDate)
            SprintResponse.fromSprint(s, isCurrent)
          }

      override def getSprintsByProject(projectId: ProjectId): EitherT[F, AppError, List[SprintResponse]] =
        for {
          today <- EitherT.rightT[F, AppError](LocalDate.now())
          projectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          project <- EitherT.fromOption[F](projectOpt, RepositoryError.NotFound("PROJECT_NOT_FOUND", s"Project $projectId not found"): AppError)

          createdLocalDate = project.createdAt.atZone(ZoneId.of("UTC")).toLocalDate
          deadlines = project.checkpoints.checkpoints.map(_.deadline)

          startDate = if (deadlines.nonEmpty) (createdLocalDate :: deadlines).min else createdLocalDate
          endDate = if (deadlines.nonEmpty) deadlines.max else startDate.plusMonths(4)

          sprints <- sprintRepo.findByDateRange(startDate, endDate).leftWiden[AppError]
        } yield
          sprints.map { s =>
            val isCurrent = !today.isBefore(s.startDate) && !today.isAfter(s.endDate)
            SprintResponse.fromSprint(s, isCurrent)
          }
