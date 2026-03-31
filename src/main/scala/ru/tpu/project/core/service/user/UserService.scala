package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdateMeta
import ru.tpu.project.http.dto.UpdateProfileMetaRequest
import ru.tpu.project.http.dto.UserResponse

trait UserService[F[_]]:
  def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse]
  def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit]

object UserService:
  def impl[F[_]: Sync](userRepo: UserRepository[F]): UserService[F] =
    new UserService[F]:
      override def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse] =
        for {
          userOpt <- userRepo.find(userId).leftWiden[AppError]

          user <- EitherT.fromOption[F](
            userOpt,
            RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError
          )
        } yield UserResponse.fromUser(user)

      override def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit] =
        for {
          userOpt <- userRepo.find(userId).leftWiden[AppError]
          user <- EitherT.fromOption[F](
            userOpt,
            RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError
          )
          capabilities <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            capabilities.contains(UserCapability.CanUpdateProfileDescription),
            (),
            ValidationError.Invalid("MISSING_CAPABILITY", "You do not have sufficient permissions to perform this action"): AppError
          )

          updateDto = DtoUserUpdate(
            userID = userId,
            email = None,
            meta = Some(DtoUserUpdateMeta(
              firstName = None,
              lastName = None,

              bio = updateReq.bio.orElse(Option(SafeString.trust[0, 512](user.meta.bio.value))),
              skills = updateReq.skills.orElse(Option(SafeString.trust[0, 256](user.meta.skills.value))),
              experience = updateReq.experience.orElse(Option(SafeString.trust[0, 256](user.meta.experience.value)))
            ))
          )

          _ <- userRepo.createOrUpdate(updateDto).leftWiden[AppError].leftMap { err =>
            err
          }
        } yield ()
