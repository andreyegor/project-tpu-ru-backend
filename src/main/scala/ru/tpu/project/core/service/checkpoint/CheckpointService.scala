package ru.tpu.project.core.service.checkpoint

import cats.data.EitherT
import cats.effect.Sync
import cats.syntax.all.*

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.checkpoint.CheckpointRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait CheckpointService[F[_]]:
  def create(userId: UserId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, AppError, ProjectCheckpointId]
  def get(id: ProjectCheckpointId): EitherT[F, AppError, ProjectCheckpoints]
  def findAll(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, CheckpointListResponse]
  def update(userId: UserId, id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, AppError, Int]
  def delete(userId: UserId, id: ProjectCheckpointId): EitherT[F, AppError, Int]

object CheckpointService:
  def impl[F[_]: Sync](
    checkpointRepo: CheckpointRepository[F],
    userRepo: UserRepository[F]
  ): CheckpointService[F] =
    new CheckpointService[F]:

      private def requireCapability(userId: UserId): EitherT[F, AppError, Unit] =
        for {
          caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanEditCheckpoints),
            (),
            ValidationError.Invalid("MISSING_CAPABILITY", "You do not have permission to edit checkpoints"): AppError
          )
        } yield ()

      override def create(userId: UserId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, AppError, ProjectCheckpointId] =
        for {
          _ <- requireCapability(userId)
          result <- checkpointRepo.create(name, checkpoints).leftWiden[AppError]
        } yield result

      override def get(id: ProjectCheckpointId): EitherT[F, AppError, ProjectCheckpoints] =
        for {
          checkpointOpt <- checkpointRepo.get(id).leftWiden[AppError]
          checkpoint <- EitherT.fromOption[F](
            checkpointOpt,
            RepositoryError.NotFound("CHECKPOINT_NOT_FOUND", s"Checkpoint $id not found"): AppError
          )
        } yield checkpoint

      override def findAll(userId: UserId, offset: Int, limit: Int): EitherT[F, AppError, CheckpointListResponse] =
        for {
          _ <- requireCapability(userId)
          result <- checkpointRepo.findAll(offset, limit).leftWiden[AppError]
        } yield
          CheckpointListResponse(
            checkpoints = result.checkpoints,
            total = result.total,
            offset = result.offset,
            limit = result.limit
          )

      override def update(userId: UserId, id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, AppError, Int] =
        for {
          _ <- requireCapability(userId)
          result <- checkpointRepo.update(id, name, checkpoints).leftWiden[AppError]
        } yield result

      override def delete(userId: UserId, id: ProjectCheckpointId): EitherT[F, AppError, Int] =
        for {
          _ <- requireCapability(userId)
          result <- checkpointRepo.delete(id).leftWiden[AppError]
        } yield result
