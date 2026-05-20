package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.effect.Clock
import cats.effect.Sync
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.usecase.dto.{DtoProjectUpdate, RoleUpdateData}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse]
  def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]

object ProjectService:
  def impl[F[_]: Sync](
    projectRepo: ProjectRepository[F],
    userRepo: UserRepository[F]
  ): ProjectService[F] =
    new ProjectService[F]:
      override def createProject(userId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectResponse] =
        for {
          caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanManageProjects),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to create projects"): AppError
          )

          now <- EitherT.liftF(Clock[F].realTimeInstant)

          newId = ProjectId.random

          newProject <- EitherT.fromEither[F](req.toProject(newId, ProjectStatus.Pending, now))

          saved <- projectRepo.create(newProject).leftWiden[AppError]
        } yield ProjectResponse.fromProject(saved)

      override def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse] =
        for {
          projectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          project <- EitherT.fromOption[F](
            projectOpt,
            RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
          )
        } yield ProjectResponse.fromProject(project)

      override def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse] =
        for {
          caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanManageProjects),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage projects"): AppError
          )

          domainDetailsUpdate: DtoProjectUpdate = req match
            case p: UpdateProjectRequest.Study => DtoProjectUpdate.Study(p.title, p.description, p.problem, p.goal, p.mvp)
            case p: UpdateProjectRequest.Case => DtoProjectUpdate.Case(p.title, p.description, p.problem, p.context, p.audience, p.requirements, p.mvp)
            case p: UpdateProjectRequest.Real => DtoProjectUpdate.Real(p.title, p.description, p.productVision, p.projectGoal, p.businessGoal, p.audience, p.requirements, p.metrics)

          existingRoles <- projectRepo.getRolesByProjectId(projectId).leftWiden[AppError]
          existingRoleIds = existingRoles.map(_.roleId).toSet

          incomingRoleIds = req.roles.flatMap(_.roleId).toSet
          roleIdsToDelete = existingRoleIds -- incomingRoleIds

          // TODO: Проверить, нет ли юзеров в roleIdsToDelete, иначе кинуть ValidationError

          rolesToInsert = req.roles.filter(_.roleId.isEmpty).map(r =>
            RoleUpdateData(r.placesCount, r.minPlacesCount, r.metaName, r.metaDescription)
          )

          rolesToUpdate = req.roles.filter(_.roleId.isDefined).map(r =>
            (r.roleId.get, RoleUpdateData(r.placesCount, r.minPlacesCount, r.metaName, r.metaDescription))
          )

          project <- projectRepo.updateProjectAggregated(
              projectId,
              domainDetailsUpdate,
              rolesToInsert,
              rolesToUpdate,
              roleIdsToDelete
            ).leftWiden[AppError]

          freshProjectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          freshProject <- EitherT.fromOption[F](
            freshProjectOpt,
            RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
          )
        } yield ProjectResponse.fromProject(freshProject)

      override def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] = {
        for {
          caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanManageProjects),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage projects"): AppError
          )

          projectOpt <- projectRepo.delete(projectId).leftWiden[AppError]
        } yield()
      }