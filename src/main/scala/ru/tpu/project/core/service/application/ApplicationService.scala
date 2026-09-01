package ru.tpu.project.core.service.application

import cats.data.EitherT
import cats.effect.Async
import cats.effect.Clock
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.application.ApplicationRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplication
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationId
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationStatus
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

trait ApplicationService[F[_]]:
  def createApplication(studentId: UserId, req: CreateApplicationRequest): EitherT[F, AppError, CreateApplicationResponse]
  def updateApplicationStatus(callerId: UserId, applicationId: ProjectRoleApplicationId, targetStatus: ProjectRoleApplicationStatus): EitherT[F, AppError, Unit]
  def listApplications(
    userId: UserId,
    mode: ApplicationListMode,
    status: Option[ProjectRoleApplicationStatus],
    projectId: Option[ProjectId],
    offset: Int,
    limit: Int
  ): EitherT[F, AppError, ListApplicationsResponse]

object ApplicationService:
  def impl[F[_]: Async](
    applicationRepo: ApplicationRepository[F],
    projectRepo: ProjectRepository[F],
    checkCapabilities: CheckCapabilities[F]
  ): ApplicationService[F] =
    new ApplicationService[F]:

      override def createApplication(studentId: UserId, req: CreateApplicationRequest): EitherT[F, AppError, CreateApplicationResponse] =
        for {
          _ <- checkCapabilities.subsetOrError(studentId, Set(UserCapability.CanApplyOnProjectRoles))

          project <- projectRepo.getProjectOwnerStatusByRoleId(req.roleId).leftWiden[AppError]

          _ <- EitherT.cond[F](
            project.status == ProjectStatus.Recruiting,
            (),
            ValidationError.Invalid("PROJECT_NOT_ACCEPTING", "Applications are only open for projects in recruiting status"): AppError
          )

          hasFreeSpots <- projectRepo.hasFreeSpots(req.roleId).leftWiden[AppError]

          _ <- EitherT.cond[F](
            hasFreeSpots,
            (),
            ValidationError.Invalid("ROLE_FULL", "No free spots available on this role"): AppError
          )

          now <- EitherT.liftF(Clock[F].realTimeInstant)

          application = ProjectRoleApplication(
            applicationID = ProjectRoleApplicationId.random,
            studentID = studentId,
            roleID = req.roleId,
            createdAt = now,
            status = ProjectRoleApplicationStatus.Pending,
          )

          _ <- applicationRepo.create(application).leftWiden[AppError]
        } yield CreateApplicationResponse(application.applicationID)

      override def listApplications(
        userId: UserId,
        mode: ApplicationListMode,
        status: Option[ProjectRoleApplicationStatus],
        projectId: Option[ProjectId],
        offset: Int,
        limit: Int
      ): EitherT[F, AppError, ListApplicationsResponse] =
        val fetch = mode match
          case ApplicationListMode.AsStudent => applicationRepo.findAsStudent(userId, status, projectId, offset, limit)
          case ApplicationListMode.AsOwner => applicationRepo.findAsOwner(userId, status, projectId, offset, limit)
        fetch.leftWiden[AppError].map { result =>
          ListApplicationsResponse(result.applications, result.total, result.offset, result.limit)
        }

      override def updateApplicationStatus(
        callerId: UserId,
        applicationId: ProjectRoleApplicationId,
        targetStatus: ProjectRoleApplicationStatus
      ): EitherT[F, AppError, Unit] =
        targetStatus match
          case ProjectRoleApplicationStatus.Cancelled =>
            for {
              _ <- checkCapabilities.subsetOrError(callerId, Set(UserCapability.CanApplyOnProjectRoles))

              application <- applicationRepo.findById(applicationId).leftWiden[AppError]
                .subflatMap(_.toRight(RepositoryError.NotFound("APPLICATION_NOT_FOUND", "Application not found"): AppError))

              _ <- EitherT.cond[F](
                application.studentID == callerId,
                (),
                AccessError.Forbidden("ACCESS_DENIED", "You can only cancel your own applications"): AppError
              )

              _ <- EitherT.cond[F](
                application.status == ProjectRoleApplicationStatus.Pending,
                (),
                ValidationError.Invalid("INVALID_APPLICATION_STATUS", "Only pending applications can be cancelled"): AppError
              )

              _ <- applicationRepo.updateStatus(applicationId, ProjectRoleApplicationStatus.Cancelled).leftWiden[AppError]
            } yield ()

          case _ =>
            for {
              _ <- checkCapabilities.subsetOrError(callerId, Set(UserCapability.CanManageOwnProjectsApplications))

              _ <- EitherT.cond[F](
                targetStatus == ProjectRoleApplicationStatus.Approved || targetStatus == ProjectRoleApplicationStatus.Rejected,
                (),
                ValidationError.Invalid("INVALID_STATUS", "Allowed statuses: Approved, Rejected"): AppError
              )

              application <- applicationRepo.findById(applicationId).leftWiden[AppError]
                .subflatMap(_.toRight(RepositoryError.NotFound("APPLICATION_NOT_FOUND", "Application not found"): AppError))

              _ <- EitherT.cond[F](
                application.status == ProjectRoleApplicationStatus.Pending,
                (),
                ValidationError.Invalid("INVALID_APPLICATION_STATUS", "Only pending applications can be updated"): AppError
              )

              project <- projectRepo.getProjectOwnerStatusByRoleId(application.roleID).leftWiden[AppError]

              _ <- EitherT.cond[F](
                project.ownerId == callerId,
                (),
                AccessError.Forbidden("ACCESS_DENIED", "You can only manage applications for your own projects"): AppError
              )

              _ <- targetStatus match
                case ProjectRoleApplicationStatus.Approved =>
                  for {
                    result <- applicationRepo.approve(application.applicationID, application.studentID, application.roleID).leftWiden[AppError]
                    _ <- if !result.approved then
                      EitherT.leftT[F, Unit](ValidationError.Invalid("ROLE_FULL", "No free spots available on this role"): AppError)
                    else if !result.hasFreeSpots then
                      applicationRepo.closePendingForRole(application.roleID).leftWiden[AppError]
                    else
                      EitherT.pure[F, AppError](())
                  } yield ()
                case _ =>
                  applicationRepo.updateStatus(applicationId, targetStatus).leftWiden[AppError]
            } yield ()
