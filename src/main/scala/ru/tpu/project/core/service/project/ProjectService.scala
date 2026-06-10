package ru.tpu.project.core.service.project

import cats.data.{EitherT, NonEmptyList}
import cats.effect.{Clock, Sync}
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.error.{AppError, RepositoryError, ValidationError}
import ru.tpu.project.core.domain.project.{ProjectId, ProjectStatus}
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.usecase.dto.*
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectId]
  def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse]
  def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def updateProjectStatus(adminId: UserId, projectId: ProjectId, status: ProjectStatus): EitherT[F, AppError, Unit]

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

//          TODO: Уточнить, реализуется ли это требование на бэкенде
//          _ <- EitherT.cond[F](
//            !req.title.toLowerCase.contains("проект"),
//            (),
//            ValidationError.Invalid("BAD_TITLE", "Название не должно содержать слово 'Проект'"): AppError
//          )

          domainDetailsUpdate: DtoProjectDetailsUpdate = req match
            case p: UpdateProjectRequest.Study =>
              val currentPrdMeta = p.prdMeta
              DtoProjectDetailsUpdate.Study(
                p.title,
                p.description,
                prdMeta = DtoUpdateStudyPrdMeta(
                  currentPrdMeta.prerequisites,
                  currentPrdMeta.projectGoal,
                  currentPrdMeta.keyFunctionality
                )
              )
            case p: UpdateProjectRequest.Case =>
              val currentPrdMeta = p.prdMeta
              DtoProjectDetailsUpdate.Case(
                p.title,
                p.description,
                prdMeta = DtoUpdateCasePrdMeta(
                  currentPrdMeta.prerequisites,

                  LimitedList.trust(
                    currentPrdMeta.audience.value.map(a =>
                      DtoAudienceSegmentUpdate(a.title, a.minAge, a.maxAge, a.description)
                    )
                  ),

                  currentPrdMeta.projectGoal,
                  currentPrdMeta.functional,
                  currentPrdMeta.problemStatement
                )
              )

            case p: UpdateProjectRequest.Real =>
              val currentPrdMeta = p.prdMeta
              DtoProjectDetailsUpdate.Real(
                p.title,
                p.description,
                prdMeta = DtoUpdateRealPrdMeta(
                  currentPrdMeta.productVision,

                  LimitedList.trust(
                    currentPrdMeta.audience.map(a =>
                      DtoAudienceSegmentUpdate(a.title, a.minAge, a.maxAge, a.description)
                    )
                  ),

                  currentPrdMeta.projectGoal,
                  currentPrdMeta.businessGoal,
                  currentPrdMeta.functional,
                  currentPrdMeta.nonFunctional,
                  currentPrdMeta.businessMetrics,
                  currentPrdMeta.projectPlan
                )
              )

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
        status: ProjectStatus
      ): EitherT[F, AppError, Unit] =
        for {
          _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanUpdateProjectStatus))

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.cond[F](
            existingProject.status == ProjectStatus.Pending,
            (),
            ValidationError.Invalid("INVALID_PROJECT_STATUS", "Project status must be Pending to change it"): AppError
          )

          nowOpt <- if (status == ProjectStatus.Approved)
            EitherT.liftF(Clock[F].realTimeInstant).map(Some(_))
          else
            EitherT.pure[F, AppError](None)

          _ <- projectRepo.updateStatus(projectId, status, nowOpt).leftWiden[AppError]
        } yield ()
