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
import ru.tpu.project.core.algebra.client.search.ProjectSearchResult
import ru.tpu.project.core.algebra.client.search.SearchSort
import ru.tpu.project.core.algebra.repository.application.ApplicationRepository
import ru.tpu.project.core.algebra.repository.like.LikeRepository
import ru.tpu.project.core.algebra.repository.platform.PlatformRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.algebra.repository.skills.SkillsRepository
import ru.tpu.project.core.algebra.repository.user.UserRepository
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.Project
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.platform.PlatformCategory
import ru.tpu.project.core.domain.project.platform.ProjectPlatformLink
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.usecase.dto.*
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserRoleTypeSkills
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.service.common.CheckCapabilities
import ru.tpu.project.core.service.user.UserCard

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, CreateProjectResponse]
  def getProject(callerId: Option[UserId], projectId: ProjectId): EitherT[F, AppError, ProjectResponse]
  def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def deleteProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def searchProjects(callerId: Option[UserId], query: ProjectSearchQuery): EitherT[F, AppError, ProjectSearchResponse]
  def updateProjectStatus(adminId: UserId, projectId: ProjectId, status: ProjectStatus): EitherT[F, AppError, Unit]
  def reviewProject(reviewerId: UserId, projectId: ProjectId, req: ReviewProjectRequest): EitherT[F, AppError, Unit]
  def getModeratorComment(callerId: UserId, projectId: ProjectId): EitherT[F, AppError, ModeratorCommentResponse]
  def promoteProject(adminId: UserId, projectId: ProjectId, isPromoted: Boolean): EitherT[F, AppError, Unit]
  def likeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def unlikeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit]
  def getMyLikedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyManagedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyParticipatingProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getMyAppliedProjects(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, ProjectSearchResponse]
  def getProjectTeam(projectId: ProjectId): EitherT[F, AppError, List[UserCard]]
  def removeTeamMember(callerId: UserId, projectId: ProjectId, targetUserId: UserId): EitherT[F, AppError, Unit]

object ProjectService:
  def impl[F[_]: Async](
    projectRepo: ProjectRepository[F],
    userRepo: UserRepository[F],
    checkCapabilities: CheckCapabilities[F],
    searchClient: ProjectSearchClient[F],
    likeRepo: LikeRepository[F],
    applicationRepo: ApplicationRepository[F],
    skillsRepo: SkillsRepository[F],
    platformRepo: PlatformRepository[F]
  )(using Logger[F]
  ): ProjectService[F] =
    new ProjectService[F]:

      private def logIndex[E <: AppError](action: String, projectId: ProjectId)(eff: F[Either[E, Unit]]): F[Unit] =
        eff.flatMap {
          case Right(_) => Async[F].unit
          case Left(e) => Logger[F].error(s"$action failed for project ${projectId.value}: ${e.code} ${e.msg}")
        }.handleErrorWith(e => Logger[F].error(e)(s"$action failed for project ${projectId.value}"))

      private def reindex(p: Project): F[Unit] =
        logIndex("Project re-index", p.id)(searchClient.index(p).value)

      private def validateRoleSkills(roles: Set[CreateProjectRolePayload]): EitherT[F, AppError, Unit] =
        val allSkillIds = roles.flatMap(_.skillIds).toList
        if allSkillIds.isEmpty then EitherT.pure(())
        else
          skillsRepo.findByIds(allSkillIds).leftWiden[AppError].flatMap { skills =>
            val roleTypeBySkillId = skills.map(s => s.skillId -> s.roleTypeId).toMap
            val invalidSkillIds = roles.toList.flatMap { role =>
              role.skillIds.toList.filter(skillId => !roleTypeBySkillId.get(skillId).contains(role.roleTypeId))
            }
            EitherT.cond[F](
              invalidSkillIds.isEmpty,
              (),
              ValidationError.Invalid(
                "SKILL_ROLE_MISMATCH",
                s"Скиллы не существуют или не относятся к указанному типу роли. ID скиллов: ${invalidSkillIds.map(_.value).mkString(", ")}"
              ): AppError
            )
          }

      private def validatePlatformLinks(
        repository: List[ProjectPlatformLink],
        taskTracker: List[ProjectPlatformLink],
        otherPlatforms: List[ProjectPlatformLink]
      ): EitherT[F, AppError, Unit] =
        val fields: List[(PlatformCategory, List[ProjectPlatformLink])] = List(
          PlatformCategory.Repository -> repository,
          PlatformCategory.TaskTracker -> taskTracker,
          PlatformCategory.OtherPlatforms -> otherPlatforms
        )

        val emptyFields = List(
          PlatformCategory.Repository -> repository,
          PlatformCategory.TaskTracker -> taskTracker
        ).collect { case (category, links) if links.isEmpty => category }
        val duplicateFields = fields.collect:
          case (category, links) if links.map(_.platformId.value).distinct.size != links.size => category

        for {
          _ <- EitherT.cond[F](
            emptyFields.isEmpty,
            (),
            ValidationError.Invalid(
              "PLATFORM_LINKS_REQUIRED",
              s"В каждом из полей repository и taskTracker должна быть указана хотя бы одна платформа. Пустые поля: ${emptyFields.mkString(", ")}"
            ): AppError
          )
          _ <- EitherT.cond[F](
            duplicateFields.isEmpty,
            (),
            ValidationError.Invalid(
              "DUPLICATE_PLATFORM",
              s"В поле нельзя указывать одну и ту же платформу дважды. Поля с дубликатами: ${duplicateFields.mkString(", ")}"
            ): AppError
          )
          platformIds = fields.flatMap(_._2.map(_.platformId))
          platforms <- platformRepo.findByIds(platformIds).leftWiden[AppError]
          categoryByPlatformId = platforms.map(p => p.platformId.value -> p.category).toMap
          invalidLinks = fields.flatMap { case (category, links) =>
            links.filterNot(link => categoryByPlatformId.get(link.platformId.value).contains(category))
          }
          _ <- EitherT.cond[F](
            invalidLinks.isEmpty,
            (),
            ValidationError.Invalid(
              "INVALID_PLATFORM",
              s"Платформы не существуют или не относятся к нужной категории поля. ID платформ: ${invalidLinks.map(_.platformId.value).mkString(", ")}"
            ): AppError
          )
        } yield ()

      override def createProject(userId: UserId, req: CreateProjectRequest): EitherT[F, AppError, CreateProjectResponse] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanCreateProjects))

          _ <- validateRoleSkills(req.roles)

          _ <- validatePlatformLinks(req.repository, req.taskTracker, req.otherPlatforms)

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
          applicationCountsByRole <- applicationRepo.countApplicantsByRole(projectId).leftWiden[AppError]
          appliedRoleIds <- callerId match
            case None => EitherT.pure[F, AppError](Set.empty[ProjectRoleId])
            case Some(uid) => applicationRepo.findAppliedRoleIds(uid, projectId).leftWiden[AppError]
        } yield ProjectResponse.fromProject(project, isLikedByMe, applicationCountsByRole, appliedRoleIds, callerId.isDefined)

      override def updateProject(userId: UserId, projectId: ProjectId, req: UpdateProjectRequest): EitherT[F, AppError, ProjectResponse] =
        for {
          _ <- checkCapabilities.subsetOrError(userId, Set(UserCapability.CanManageOwnProjects))

          userOpt <- userRepo.find(userId).leftWiden[AppError]
          user <- EitherT.fromOption[F](userOpt, RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError)

          isModeratorOrAdmin = user.roles.exists(r => r.typeMeta == Moderator || r.typeMeta == Admin)
          isMentor = user.roles.exists(_.typeMeta == Mentor)

          _ <- if !isModeratorOrAdmin && isMentor then
            val attemptsToModifyRolesOrTags = req.roles.isDefined || req.tagIds.isDefined || req.roleIdsToDelete.isDefined
            EitherT.cond[F](
              !attemptsToModifyRolesOrTags,
              (),
              AccessError.Forbidden("FORBIDDEN_EDIT_FIELD", "Mentors are not allowed to edit roles, checkpoints, or tags"): AppError
            )
          else EitherT.pure[F, AppError](())

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.cond[F](
            existingProject.ownerId == userId,
            (),
            AccessError.Forbidden("ACCESS_DENIED", "You can only edit your own projects"): AppError
          )

          // Валидация платформ — только если хотя бы одно поле пришло
          _ <- if req.repository.isDefined || req.taskTracker.isDefined || req.otherPlatforms.isDefined then
            validatePlatformLinks(
              req.repository.getOrElse(existingProject.repository),
              req.taskTracker.getOrElse(existingProject.taskTracker),
              req.otherPlatforms.getOrElse(existingProject.otherPlatforms)
            )
          else EitherT.pure[F, AppError](())

          // PATCH-семантика ролей: применяются только переданные операции,
          // роли, не упомянутые в запросе, остаются без изменений
          existingRoleIds = existingProject.roles.map(_.roleId)

          roleReconciliation <- (req.roles, req.roleIdsToDelete) match
            case (None, None) =>
              EitherT.pure[F, AppError](
                (None: Option[Set[ProjectRoleId]], None: Option[List[RoleUpdateData]], None: Option[List[(ProjectRoleId, RoleUpdateData)]])
              )
            case (incomingRolesOpt, deleteIdsOpt) =>
              val unknownRoleIds =
                incomingRolesOpt.map(_.flatMap(_.roleId).toSet).getOrElse(Set.empty) ++
                  deleteIdsOpt.getOrElse(Set.empty) --
                  existingRoleIds
              val toInsertOpt = incomingRolesOpt.map(_.filter(_.roleId.isEmpty).map(r =>
                RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId)
              ))
              val toUpdateOpt = incomingRolesOpt.map(_.filter(_.roleId.isDefined).map(r =>
                (r.roleId.get, RoleUpdateData(r.placesCount, r.minPlacesCount, r.roleTypeId))
              ))
              for
                _ <- EitherT.cond[F](
                  unknownRoleIds.isEmpty,
                  (),
                  ValidationError.Invalid(
                    "UNKNOWN_ROLE_IDS",
                    s"Роли не принадлежат этому проекту. ID ролей: ${unknownRoleIds.map(_.value).mkString(", ")}"
                  ): AppError
                )
                occupied <- NonEmptyList.fromList(deleteIdsOpt.fold(List.empty[ProjectRoleId])(_.toList)) match
                  case None => EitherT.pure[F, AppError](Set.empty[ProjectRoleId])
                  case Some(rolesList) => projectRepo.getOccupiedRoles(rolesList).leftWiden[AppError]
                _ <- EitherT.cond[F](
                  occupied.isEmpty,
                  (),
                  ValidationError.Invalid(
                    "ROLES_OCCUPIED",
                    s"Невозможно удалить роли, так как на них уже есть участники. ID занятых ролей: ${occupied.map(_.value).mkString(", ")}"
                  ): AppError
                )
                // Нельзя уменьшить количество мест ниже числа занятых участников
                occupiedCounts <- NonEmptyList.fromList(toUpdateOpt.fold(List.empty[ProjectRoleId])(_.map(_._1))) match
                  case None => EitherT.pure[F, AppError](Map.empty[ProjectRoleId, Int])
                  case Some(roleIds) => projectRepo.getOccupiedCounts(roleIds).leftWiden[AppError]
                shrinked = toUpdateOpt.fold(List.empty[(ProjectRoleId, RoleUpdateData)])(identity)
                  .filter { case (roleId, data) => occupiedCounts.getOrElse(roleId, 0) > data.placesCount }
                _ <- EitherT.cond[F](
                  shrinked.isEmpty,
                  (),
                  ValidationError.Invalid(
                    "PLACES_OCCUPIED",
                    s"Невозможно уменьшить количество мест ниже числа занятых. ID ролей: ${shrinked.map(_._1.value).mkString(", ")}"
                  ): AppError
                )
              yield (deleteIdsOpt, toInsertOpt, toUpdateOpt)

          (roleIdsToDelete, rolesToInsert, rolesToUpdate) = roleReconciliation

          // Set-reconciliation тегов — только если tagIds пришли
          existingTagIds = existingProject.tags.map(_.tagId)
          (tagsToInsert, tagsToDelete) = req.tagIds match
            case None => (None, None)
            case Some(incomingIds) => (Some(incomingIds -- existingTagIds), Some(existingTagIds -- incomingIds))

          // Мерж платформ: если хоть одно поле пришло - беру остальные из existingProject
          anyPlatformDefined = req.repository.isDefined || req.taskTracker.isDefined || req.otherPlatforms.isDefined
          effectiveRepository = if anyPlatformDefined then Some(req.repository.getOrElse(existingProject.repository)) else None
          effectiveTaskTracker = if anyPlatformDefined then Some(req.taskTracker.getOrElse(existingProject.taskTracker)) else None
          effectiveOtherPlatforms = if anyPlatformDefined then Some(req.otherPlatforms.getOrElse(existingProject.otherPlatforms)) else None

          updateDto = DtoProjectUpdate(
            title = req.title,
            description = req.description,
            prdMeta = req.toDetailsUpdate,
            roleIdsToDelete = roleIdsToDelete,
            rolesToInsert = rolesToInsert,
            rolesToUpdate = rolesToUpdate,
            primaryTagId = req.primaryTagId,
            tagsToInsert = tagsToInsert,
            tagsToDelete = tagsToDelete,
            repository = effectiveRepository,
            taskTracker = effectiveTaskTracker,
            otherPlatforms = effectiveOtherPlatforms,
            customCheckpoints = req.customCheckpoints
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
            logIndex("Project delete from index", projectId)(searchClient.delete(projectId).value)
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
                statuses = if query.statuses.isEmpty then List(ProjectStatus.Recruiting, ProjectStatus.RecruitmentCompleted, ProjectStatus.InProgress, ProjectStatus.Completed) else query.statuses
              )
              val publicStatusesOnly = (normalized.statuses.toSet -- Set(ProjectStatus.Recruiting, ProjectStatus.RecruitmentCompleted, ProjectStatus.InProgress, ProjectStatus.Completed)).isEmpty
              EitherT.cond[F](
                publicStatusesOnly,
                normalized,
                AccessError.Forbidden("INSUFFICIENT_PERMISSIONS", "You do not have permission to do this."): AppError
              )

          appliedProjectIds <-
            if effectiveQuery.onlyApplied then
              callerId match
                case None => EitherT.pure[F, AppError](List.empty[ProjectId])
                case Some(uid) => applicationRepo.findAllAppliedProjectIds(uid).leftWiden[AppError]
            else EitherT.pure[F, AppError](List.empty[ProjectId])

          result <-
            if effectiveQuery.onlyApplied && appliedProjectIds.isEmpty then
              EitherT.pure[F, AppError](ProjectSearchResult(List.empty, 0L))
            else
              for {
                userVector <-
                  if effectiveQuery.sort == SearchSort.Relevance then
                    callerId match
                      case None => EitherT.pure[F, AppError](None)
                      case Some(uid) =>
                        userRepo.findVectors(List(uid)).leftWiden[AppError].map { rows =>
                          rows.headOption.flatMap(row => combineVectors(row.tagsVector, row.textVector))
                        }
                  else EitherT.pure[F, AppError](None)
                r <- searchClient.search(effectiveQuery, userVector, appliedProjectIds).leftWiden[AppError]
              } yield r
          projects <- projectRepo.findMany(result.ids).leftWiden[AppError]
          userSkills <- (callerId, effectiveQuery.sort) match
            case (Some(uid), SearchSort.Relevance) =>
              userRepo.find(uid).leftWiden[AppError].map(_.map(_.meta.skills).getOrElse(List.empty))
            case _ => EitherT.pure[F, AppError](List.empty[UserRoleTypeSkills])
          likedIds <- callerId match
            case None => EitherT.pure[F, AppError](Set.empty[ProjectId])
            case Some(uid) => likeRepo.likedProjectIds(uid, projects.map(_.id)).leftWiden[AppError]
        } yield
          ProjectSearchResponse(
            hits = projects.map(p =>
              ProjectResponse.fromProject(
                p,
                callerId.map(_ => likedIds.contains(p.id)),
                roleRelevance = roleRelevance(p, userSkills)
              )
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

          nowOpt <- if (status == ProjectStatus.Recruiting)
            EitherT.liftF(Clock[F].realTimeInstant).map(Some(_))
          else
            EitherT.pure[F, AppError](None)

          _ <- projectRepo.updateStatus(projectId, status, nowOpt, None).leftWiden[AppError]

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

          nowOpt <- if req.verdict == ProjectStatus.Recruiting then
            EitherT.liftF(Clock[F].realTimeInstant).map(Some(_))
          else
            EitherT.pure[F, AppError](None)

          _ <- projectRepo.updateStatus(projectId, req.verdict, nowOpt, req.comment.map(_.trim).filter(_.nonEmpty)).leftWiden[AppError]

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ()

      override def getModeratorComment(callerId: UserId, projectId: ProjectId): EitherT[F, AppError, ModeratorCommentResponse] =
        for {
          userOpt <- userRepo.find(callerId).leftWiden[AppError]
          user <- EitherT.fromOption[F](userOpt, RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError)

          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          isModeratorOrAdmin = user.roles.exists(r => r.typeMeta == Moderator || r.typeMeta == Admin)

          _ <- EitherT.cond[F](
            isModeratorOrAdmin || existingProject.ownerId == callerId,
            (),
            AccessError.Forbidden("INSUFFICIENT_PERMISSIONS", "Only project owner, moderators and admins can view the moderation comment"): AppError
          )

          comment <- projectRepo.findModeratorComment(projectId).leftWiden[AppError]
        } yield ModeratorCommentResponse(comment)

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
            case err => err: AppError
        } yield ()

      override def unlikeProject(userId: UserId, projectId: ProjectId): EitherT[F, AppError, Unit] =
        likeRepo.unlike(projectId, userId).leftWiden[AppError]

      private def combineVectors(tags: Option[Array[Double]], text: Option[Array[Double]]): Option[Array[Double]] =
        (tags, text) match
          case (Some(t), Some(tx)) => Some(t.zip(tx).map((a, b) => (a + b) / 2))
          case (Some(t), None) => Some(t)
          case (None, Some(tx)) => Some(tx)
          case (None, None) => None

      private def roleRelevance(project: Project, userSkills: List[UserRoleTypeSkills]): Map[ProjectRoleId, Double] =
        if userSkills.isEmpty then Map.empty
        else project.roles.map(r => r.roleId -> roleRelevanceScore(r, userSkills)).toMap

      private def roleRelevanceScore(role: ProjectRole, userSkills: List[UserRoleTypeSkills]): Double =
        if role.skills.isEmpty then 0.0
        else
          val userSkillIds = userSkills
            .filter(_.roleTypeId == role.roleType.id)
            .flatMap(_.skills.map(_.skillId))
            .toSet
          val matched = role.skills.count(s => userSkillIds.contains(s.skillId))
          math.round(matched.toDouble / role.skills.size * 100.0) / 100.0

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

      override def getProjectTeam(projectId: ProjectId): EitherT[F, AppError, List[UserCard]] =
        for {
          projectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          _ <- EitherT.fromOption[F](
            projectOpt,
            RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
          )
          userIds <- projectRepo.findTeam(projectId).leftWiden[AppError]
          users <- userRepo.findMany(userIds).leftWiden[AppError]
        } yield users.map(UserCard.fromUser)

      override def removeTeamMember(
        callerId: UserId,
        projectId: ProjectId,
        targetUserId: UserId
      ): EitherT[F, AppError, Unit] =
        for {
          existingProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          callerCaps <- checkCapabilities.find(callerId)
          isAdmin = callerCaps.contains(UserCapability.CanManageAnyProjectTeams)

          // TODO: пока что не даём доступ наставнику, позже будет добавлено
          // isOwnerAndHasCap = existingProject.ownerId == callerId && callerCaps.contains(UserCapability.CanManageOwnProjectTeams)

          _ <- EitherT.cond[F](
            isAdmin,
            (),
            AccessError.Forbidden("ACCESS_DENIED", "You do not have permission to manage this project's team"): AppError
          )

          _ <- EitherT.cond[F](
            existingProject.status == ProjectStatus.Recruiting,
            (),
            ValidationError.Invalid("INVALID_PROJECT_STATUS", "Students can only be removed from team while project is in Recruiting status"): AppError
          )

          deletedCount <- projectRepo.removeTeamMember(projectId, targetUserId).leftWiden[AppError]

          _ <- EitherT.cond[F](
            deletedCount > 0,
            (),
            RepositoryError.NotFound("TEAM_MEMBER_NOT_FOUND", "User is not a member of this project team"): AppError
          )

          freshProject <- projectRepo.find(projectId)
            .leftWiden[AppError]
            .subflatMap(_.toRight(RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError))

          _ <- EitherT.liftF(reindex(freshProject))
        } yield ()
