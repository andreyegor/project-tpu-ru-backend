package ru.tpu.project.core.service.tag

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.tag.TagRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.tag.ProjectTag
import ru.tpu.project.core.domain.project.tag.ProjectTagId
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

trait TagService[F[_]]:
  def findTags(query: String, offset: Int, limit: Int): EitherT[F, AppError, TagListResponse]
  def findTag(id: ProjectTagId): EitherT[F, AppError, ProjectTag]
  def createTag(adminId: UserId, payload: CreateTagRequest): EitherT[F, AppError, CreateTagResponse]
  def updateTag(adminId: UserId, payload: UpdateTagRequest): EitherT[F, AppError, Unit]
  def deleteTag(adminId: UserId, tagId: ProjectTagId): EitherT[F, AppError, Unit]

object TagService:
  def impl[F[_]: Sync](
    tagRepo: TagRepository[F],
    checkCapabilities: CheckCapabilities[F]
  ): TagService[F] = new TagService[F]:

    override def createTag(adminId: UserId, payload: CreateTagRequest): EitherT[F, AppError, CreateTagResponse] =
      for {
        _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanEditTags))

        newId = ProjectTagId.random
        newTag = ProjectTag(newId, SafeString.trust(payload.tagName))

        _ <- tagRepo.create(newTag).leftWiden[AppError]
      } yield CreateTagResponse.fromTag(newTag)

    override def findTags(query: String, offset: Int, limit: Int): EitherT[F, AppError, TagListResponse] =
      for {
        result <- tagRepo.findAll(query, offset, limit).leftWiden[AppError]
      } yield
        TagListResponse(
          tags = result.tags,
          total = result.total,
          offset = result.offset,
          limit = result.limit
        )

    override def findTag(id: ProjectTagId): EitherT[F, AppError, ProjectTag] =
      for {
        tagOpt <- tagRepo.findById(id).leftWiden[AppError]
        tag <- EitherT.fromOption[F](
          tagOpt,
          RepositoryError.NotFound("TAG_NOT_FOUND", "Tag not found"): AppError
        )
      } yield tag

    override def updateTag(adminId: UserId, request: UpdateTagRequest): EitherT[F, AppError, Unit] =
      for {
        _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanEditTags))
        _ <- tagRepo.update(request.toTag).leftWiden[AppError]
      } yield ()

    override def deleteTag(adminId: UserId, tagId: ProjectTagId): EitherT[F, AppError, Unit] =
      for {
        _ <- checkCapabilities.subsetOrError(adminId, Set(UserCapability.CanEditTags))
        _ <- tagRepo.delete(tagId).leftWiden[AppError]
      } yield ()
