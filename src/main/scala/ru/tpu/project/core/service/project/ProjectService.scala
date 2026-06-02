package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.data.NonEmptyList
import cats.effect.Clock
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectDetailsUpdate
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectUpdate
import ru.tpu.project.core.domain.project.usecase.dto.RoleUpdateData
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectId]
  def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse]
  def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def updateProjectStatus(adminId: UserId, projectId: ProjectId, status: String): EitherT[F, AppError, Unit]

object ProjectService:
  def impl[F[_]: Sync](
    projectRepo: ProjectRepository[F],
    checkCapabilities: CheckCapabilities[F]
  ): ProjectService[F] =
    new ProjectService[F]:
      override def createProject(userId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectId] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanCreateProjects))

          now <- EitherT.liftF(Clock[F].realTimeInstant)

          newProject <- EitherT.fromEither[F](req.toCreateProjectPayload(using now))

          _ <- projectRepo.create(newProject).leftWiden[AppError]
        } yield newProject.id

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
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanManageProjects))

          domainDetailsUpdate: DtoProjectDetailsUpdate = req match
            case p: UpdateProjectRequest.Study => DtoProjectDetailsUpdate.Study(p.title, p.description, p.problem, p.goal, p.mvp)
            case p: UpdateProjectRequest.Case => DtoProjectDetailsUpdate.Case(p.title, p.description, p.problem, p.context, p.audience, p.requirements, p.mvp)
            case p: UpdateProjectRequest.Real => DtoProjectDetailsUpdate.Real(p.title, p.description, p.productVision, p.projectGoal, p.businessGoal, p.audience, p.requirements, p.metrics)

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          existingRoleIds = existingProject.roles.map(_.roleId)

          incomingRoleIds = req.roles.flatMap(_.roleId).toSet
          roleIdsToDelete = existingRoleIds -- incomingRoleIds

          occupiedRoles <- NonEmptyList.fromList(roleIdsToDelete.toList) match
            case None =>
              EitherT.pure[F, AppError](Set.empty[ProjectRoleId])
            case Some(roleIdsList) =>
              projectRepo.getOccupiedRoles(roleIdsList).leftWiden[AppError]

          _ <- EitherT.cond[F](
            occupiedRoles.isEmpty,
            (),
            ValidationError.Invalid(
              "ROLES_OCCUPIED",
              s"Невозможно удалить роли, так как на них уже есть участники. ID занятых ролей: ${occupiedRoles.map(_.value).mkString(", ")}"
            ): AppError
          )

          existingTagIds = existingProject.tags.map(_.tagId)
          incomingTagIds = req.tagIds

          tagsToInsert = incomingTagIds -- existingTagIds
          tagsToDelete = existingTagIds -- incomingTagIds

          updateDto = DtoProjectUpdate(
            details = domainDetailsUpdate,
            roleIdsToDelete = existingRoleIds -- incomingRoleIds,
            rolesToInsert = req.roles.filter(_.roleId.isEmpty).map(r =>
              RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId, r.metaDescription)
            ),
            rolesToUpdate = req.roles.filter(_.roleId.isDefined).map(r =>
              (r.roleId.get, RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId, r.metaDescription))
            ),
            tagsToInsert = incomingTagIds -- existingTagIds,
            tagsToDelete = existingTagIds -- incomingTagIds
          )

          _ <- projectRepo.updateProjectAggregated(projectId, updateDto).leftWiden[AppError]

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))
        } yield ProjectResponse.fromProject(freshProject)

      override def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanManageProjects))
          _ <- projectRepo.delete(projectId).leftWiden[AppError]
        } yield ()

      override def updateProjectStatus(
        adminId: UserId,
        projectId: ProjectId,
        status: String
      ): EitherT[F, AppError, Unit] =
        for {
          _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanApproveProjects))

          targetStatus <- EitherT.fromOption[F](
            status.toLowerCase match {
              case "approved" => Some(ProjectStatus.Active)
              case "rejected" => Some(ProjectStatus.Archived)
              case _ => None
            },
            ValidationError.Invalid("INVALID_STATUS", "Invalid status. Allowed statuses are Approved, Rejected"): AppError
          )

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.cond[F](
            existingProject.status == ProjectStatus.Pending,
            (),
            ValidationError.Invalid("INVALID_PROJECT_STATUS", "Project status must be Pending to change it"): AppError
          )

          nowOpt <- if (targetStatus == ProjectStatus.Active)
            EitherT.liftF(Clock[F].realTimeInstant).map(Some(_))
          else
            EitherT.pure[F, AppError](None)

          _ <- projectRepo.updateStatus(projectId, targetStatus, nowOpt).leftWiden[AppError]
        } yield ()
