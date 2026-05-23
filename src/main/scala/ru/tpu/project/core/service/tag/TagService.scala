package ru.tpu.project.core.service.tag

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.tag.TagRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{AppError, RepositoryError, ValidationError}
import ru.tpu.project.core.domain.project.tag.{ProjectTag, ProjectTagId}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait TagService[F[_]]:
  def findTags(query: String, offset: Int, limit: Int): EitherT[F, AppError, List[ProjectTag]]
  def findTag(id: ProjectTagId): EitherT[F, AppError, ProjectTag]
  def createTag(adminId: UserId, payload: CreateTagRequest): EitherT[F, AppError, ProjectTagId]
  def updateTag(adminId: UserId, payload: UpdateTagRequest): EitherT[F, AppError, Unit]
  def deleteTag(adminId: UserId, tagId: ProjectTagId): EitherT[F, AppError, Unit]

object TagService:
  def impl[F[_]: Sync](
                        tagRepo: TagRepository[F],
                        userRepo: UserRepository[F]
                      ): TagService[F] = new TagService[F]:

    private def checkCanEditTags(userId: UserId): EitherT[F, AppError, Unit] =
      for {
        caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
        _ <- EitherT.cond[F](
          caps.contains(UserCapability.CanEditTags),
          (),
          ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to edit tags"): AppError
        )
      } yield ()


    override def createTag(adminId: UserId, payload: CreateTagRequest): EitherT[F, AppError, ProjectTagId] =
      for {
        _ <- checkCanEditTags(adminId)

        newId = ProjectTagId.random
        newTag = ProjectTag(newId, SafeString.trust(payload.tagName))

        _ <- tagRepo.create(newTag).leftWiden[AppError]
      } yield newId

    override def findTags(query: String, offset: Int, limit: Int): EitherT[F, AppError, List[ProjectTag]] = {
      tagRepo.findAll(query, offset, limit).leftWiden[AppError]
    }

    override def findTag(id: ProjectTagId): EitherT[F, AppError, ProjectTag] = {
      for {
        tagOpt <- tagRepo.findById(id).leftWiden[AppError]
        tag <- EitherT.fromOption[F](
          tagOpt,
          RepositoryError.NotFound("TAG_NOT_FOUND", "Tag not found"): AppError
        )
      } yield tag
    }

    override def updateTag(adminId: UserId, request: UpdateTagRequest): EitherT[F, AppError, Unit] = {
      for {
        _ <- checkCanEditTags(adminId)
        _ <- tagRepo.update(request.toTag).leftWiden[AppError]
      } yield ()
    }

    override def deleteTag(adminId: UserId, tagId: ProjectTagId): EitherT[F, AppError, Unit] = {
      for {
        _ <- checkCanEditTags(adminId)
        _ <- tagRepo.delete(tagId).leftWiden[AppError]
      } yield()
    }