package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.data.NonEmptyList
import cats.effect.Async
import cats.effect.Clock
import cats.implicits.catsSyntaxApplicativeError
import cats.implicits.toBifunctorOps
import cats.implicits.toFlatMapOps
import org.typelevel.log4cats.Logger

import ru.tpu.project.core.algebra.client.search.ProjectSearchClient
import ru.tpu.project.core.algebra.client.search.ProjectSearchQuery
import ru.tpu.project.core.algebra.client.search.SearchSort
import ru.tpu.project.core.algebra.repository.application.ApplicationRepository
import ru.tpu.project.core.algebra.repository.like.LikeRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.algebra.repository.user.UserRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.Project
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.usecase.dto.*
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.service.common.CheckCapabilities

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, CreateProjectResponse]
  def getProject(callerId: Option[UserId], projectId: ProjectId): EitherT[F, AppError, ProjectResponse]
  def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def searchProjects(callerId: Option[UserId], query: ProjectSearchQuery): EitherT[F, AppError, ProjectSearchResponse]
  def updateProjectStatus(adminId: UserId, projectId: ProjectId, status: ProjectStatus): EitherT[F, AppError, Unit]
  def reviewProject(reviewerId: UserId, projectId: ProjectId, req: ReviewProjectRequest): EitherT[F, AppError, Unit]
  def promoteProject(adminId: UserId, projectId: ProjectId, isPromoted: Boolean): EitherT[F, AppError, Unit]
  def likeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def unlikeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def getMyLikedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyManagedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyParticipatingProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyAppliedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]

object ProjectService:
  def impl[F[_]: Async](
    projectRepo: ProjectRepository[F],
    userRepo: UserRepository[F],
    checkCapabilities: CheckCapabilities[F],
    searchClient: ProjectSearchClient[F],
    likeRepo: LikeRepository[F],
    applicationRepo: ApplicationRepository[F]
  )(using Logger[F]
  ): ProjectService[F] =
    new ProjectService[F]:
      private def validateProjectTitle(
        title: SafeString[35, 100]
      ): Either[AppError, Unit] =
        if title.value.toLowerCase.contains("проект") then
          Left(ValidationError.Invalid("FORBIDDEN_WORD_IN_TITLE", "Название не должно содержать слово 'проект'"))
        else
          Right(())

      private def logIndex[Min <: Int & Singleton, Max <: Int & Singleton, E <: AppError](
        action: SafeString[Min, Max],
        projectId: ProjectId
      )(eff: F[Either[E, Unit]]): F[Unit] =
        eff.flatMap {
          case Right(_) => Async[F].unit
          case Left(e) => Logger[F].error(s"${action.value} failed for project ${projectId.value}: ${e.code} ${e.msg}")
        }.handleErrorWith(e => Logger[F].error(e)(s"${action.value} failed for project ${projectId.value}"))

      private def reindex(p: Project): F[Unit] =
        logIndex(SafeString.trust[1, 100]("Project re-index"), p.id)(searchClient.index(p).value)

      override def createProject(userId: UserId, req: CreateProjectRequest): EitherT[F, AppError, CreateProjectResponse] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanCreateProjects))

          _ <- EitherT.fromEither[F](validateProjectTitle(req.meta.title))

          now <- EitherT.liftF(Clock[F].realTimeInstant)

          newProject <- EitherT.fromEither[F](req.toCreateProjectPayload(userId)(using now))

          _ <- projectRepo.create(newProject).leftWiden[AppError]

          _ <- EitherT.liftF[F, AppError, Unit](
            projectRepo.find(newProject.id).value.flatMap {
              case Right(Some(p)) => reindex(p)
              case Right(None) =>
                Logger[F].error(s"Project ${newProject.id.value} not found right after create")
              case Left(e) =>
                Logger[F].error(s"Failed to load project ${newProject.id.value} for indexing: ${e.code} ${e.msg}")
            }.handleErrorWith(e => Logger[F].error(e)(s"Failed to load project ${newProject.id.value} for indexing"))
          )
        } yield CreateProjectResponse(newProject.id)

      override def getProject(callerId: Option[UserId], projectId: ProjectId): EitherT[F, AppError, ProjectResponse] =
        for {
          projectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          project <- EitherT.fromOption[F](
            projectOpt,
            RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
          )
          isLikedByMe <- callerId match
            case None => EitherT.pure[F, AppError](None)
            case Some(uid) =>
              likeRepo.likedProjectIds(uid, List(projectId)).leftWiden[AppError]
                .map(liked => Some(liked.contains(projectId)))
        } yield ProjectResponse.fromProject(project, isLikedByMe)

      override def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanManageOwnProjects))

          _ <- EitherT.fromEither[F](validateProjectTitle(req.title))

          userOpt <- userRepo.find(userId).leftWiden[AppError]
          user <- EitherT.fromOption[F](userOpt, RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError)

          isModeratorOrAdmin = user.roles.exists(r => r.typeMeta == Moderator || r.typeMeta == Admin)
          isMentor = user.roles.exists(_.typeMeta == Mentor)

          _ <- if !isModeratorOrAdmin && isMentor then
            val attemptsToModifyRolesOrTags = req.roles.nonEmpty || req.tagIds.nonEmpty
            EitherT.cond[F](
              !attemptsToModifyRolesOrTags,
              (),
              AccessError.Forbidden("FORBIDDEN_EDIT_FIELD", "Mentors are not allowed to edit roles, checkpoints, or tags"): AppError
            )
          else EitherT.pure[F, AppError](())

          domainDetailsUpdate: DtoProjectDetailsUpdate = req.toDetailsUpdate

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.cond[F](
            existingProject.ownerId == userId,
            (),
            AccessError.Forbidden("ACCESS_DENIED", "You can only edit your own projects"): AppError
          )

          existingRoleIds = existingProject.roles.map(_.roleId)

          incomingRoleIds = req.roles.flatMap(_.roleId).toSet

          unknownRoleIds = incomingRoleIds -- existingRoleIds
          _ <- EitherT.cond[F](
            unknownRoleIds.isEmpty,
            (),
            ValidationError.Invalid(
              "UNKNOWN_ROLE_IDS",
              s"Роли не принадлежат этому проекту. ID ролей: ${unknownRoleIds.map(_.value).mkString(", ")}"
            ): AppError
          )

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

          updateDto = DtoProjectUpdate(
            details = domainDetailsUpdate,
            roleIdsToDelete = existingRoleIds -- incomingRoleIds,
            rolesToInsert = req.roles.filter(_.roleId.isEmpty).map(r =>
              RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId, r.metaDescription)
            ),
            rolesToUpdate = req.roles.filter(_.roleId.isDefined).map(r =>
              (r.roleId.get, RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId, r.metaDescription))
            ),
            primaryTagId = req.primaryTagId,
            tagsToInsert = incomingTagIds -- existingTagIds,
            tagsToDelete = existingTagIds -- incomingTagIds
          )

          _ <- projectRepo.updateProjectAggregated(projectId, updateDto).leftWiden[AppError]

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ProjectResponse.fromProject(freshProject)

      override def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanManageOwnProjects))
          _ <- projectRepo.delete(projectId).leftWiden[AppError]
          _ <- EitherT.liftF[F, AppError, Unit](
            logIndex(SafeString.trust[35, 100]("Project delete from index"), projectId)(searchClient.delete(projectId).value)
          )
        } yield ()

      override def searchProjects(callerId: Option[UserId], query: ProjectSearchQuery): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          canSearchAny <- callerId match
            case Some(id) => checkCapabilities.isSubset(id, Set(UserCapability.CanSearchAnyProjects))
            case None => EitherT.rightT[F, AppError](false)

          effectiveQuery <-
            if canSearchAny then EitherT.rightT[F, AppError](query)
            else
              val normalized = query.copy(
                statuses = if query.statuses.isEmpty then List(ProjectStatus.Approved, ProjectStatus.Active, ProjectStatus.Completed) else query.statuses
              )
              val publicStatusesOnly = (normalized.statuses.toSet -- Set(ProjectStatus.Approved, ProjectStatus.Active, ProjectStatus.Completed)).isEmpty
              EitherT.cond[F](
                publicStatusesOnly,
                normalized,
                AccessError.Forbidden("INSUFFICIENT_PERMISSIONS", "You do not have permission to do this."): AppError
              )

          userVector <-
            if effectiveQuery.sort == SearchSort.Relevance then
              callerId match
                case None => EitherT.pure[F, AppError](None)
                case Some(uid) =>
                  userRepo.findVectors(List(uid)).leftWiden[AppError].map { rows =>
                    rows.headOption.flatMap(row => combineVectors(row.tagsVector, row.textVector))
                  }
            else EitherT.pure[F, AppError](None)
          result <- searchClient.search(effectiveQuery, userVector).leftWiden[AppError]
          projects <- projectRepo.findMany(result.ids).leftWiden[AppError]
          likedIds <- callerId match
            case None => EitherT.pure[F, AppError](Set.empty[ProjectId])
            case Some(uid) => likeRepo.likedProjectIds(uid, projects.map(_.id)).leftWiden[AppError]
        } yield
          ProjectSearchResponse(
            hits = projects.map(p =>
              ProjectResponse.fromProject(p, callerId.map(_ => likedIds.contains(p.id)))
            ),
            total = result.total,
            offset = query.offset,
            limit = query.limit
          )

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

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ()

      override def reviewProject(
        reviewerId: UserId,
        projectId: ProjectId,
        req: ReviewProjectRequest
      ): EitherT[F, AppError, Unit] =
        for {
          userOpt <- userRepo.find(reviewerId).leftWiden[AppError]
          user <- EitherT.fromOption[F](userOpt, RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError)

          reviewerRole <- EitherT.fromOption[F](
            user.roles.find(r => r.typeMeta == Moderator || r.typeMeta == Admin),
            AccessError.Forbidden("INSUFFICIENT_PERMISSIONS", "Only moderators and admins can review projects"): AppError
          )

          _ <- req.verdict match
            case ProjectStatus.NeedsRework | ProjectStatus.Rejected =>
              EitherT.cond[F](
                req.comment.exists(_.trim.nonEmpty),
                (),
                ValidationError.Invalid("COMMENT_REQUIRED", "Comment is required when verdict is NeedsRework or Rejected"): AppError
              )
            case _ =>
              EitherT.pure[F, AppError](())

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.cond[F](
            existingProject.status.canTransitionTo(req.verdict, reviewerRole),
            (),
            ValidationError.Invalid("INVALID_STATUS_TRANSITION", s"Cannot transition project status from ${existingProject.status} to ${req.verdict}"): AppError
          )

          nowOpt <- if req.verdict == ProjectStatus.Approved then
            EitherT.liftF(Clock[F].realTimeInstant).map(Some(_))
          else
            EitherT.pure[F, AppError](None)

          _ <- projectRepo.updateStatus(projectId, req.verdict, nowOpt).leftWiden[AppError]

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ()

      override def promoteProject(adminId: UserId, projectId: ProjectId, isPromoted: Boolean): EitherT[F, AppError, Unit] =
        for {
          _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanPromoteProject))
          _ <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))
          _ <- projectRepo.updatePromoted(projectId, isPromoted).leftWiden[AppError]

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ()

      override def likeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] =
        for {
          now <- EitherT.liftF(Clock[F].realTimeInstant)
          _ <- likeRepo.like(projectId, userId, now).leftMap:
            case RepositoryError.NotFound(_, _) => RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
            case other => other: AppError
        } yield ()

      override def unlikeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] =
        likeRepo.unlike(projectId, userId).leftWiden[AppError]

      private def combineVectors(tags: Option[Array[Double]], text: Option[Array[Double]]): Option[Array[Double]] =
        (tags, text) match
          case (Some(t), Some(tx)) => Some(t.zip(tx).map((a, b) => (a + b) / 2))
          case (Some(t), None) => Some(t)
          case (None, Some(tx)) => Some(tx)
          case (None, None) => None

      private def loadWithLikes(userId: UserId, ids: List[ProjectId], total: Long, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          projects <- projectRepo.findMany(ids).leftWiden[AppError]
          likedIds <- likeRepo.likedProjectIds(userId, projects.map(_.id)).leftWiden[AppError]
        } yield
          ProjectSearchResponse(
            hits = projects.map(p => ProjectResponse.fromProject(p, Some(likedIds.contains(p.id)))),
            total = total,
            offset = offset,
            limit = limit
          )

      override def getMyLikedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          (ids, total) <- likeRepo.findAllLikedIds(userId, offset, limit).leftWiden[AppError]
          projects <- projectRepo.findMany(ids).leftWiden[AppError]
        } yield
          ProjectSearchResponse(
            hits = projects.map(p => ProjectResponse.fromProject(p, Some(true))),
            total = total,
            offset = offset,
            limit = limit
          )

      override def getMyManagedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          (ids, total) <- projectRepo.findIdsByOwnerId(userId, offset, limit).leftWiden[AppError]
          result <- loadWithLikes(userId, ids, total, offset, limit)
        } yield result

      override def getMyParticipatingProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          (ids, total) <- projectRepo.findIdsByParticipantId(userId, offset, limit).leftWiden[AppError]
          result <- loadWithLikes(userId, ids, total, offset, limit)
        } yield result

      override def getMyAppliedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse] =
        for {
          (ids, total) <- applicationRepo.findProjectIdsByApplicant(userId, offset, limit).leftWiden[AppError]
          result <- loadWithLikes(userId, ids, total, offset, limit)
        } yield result
