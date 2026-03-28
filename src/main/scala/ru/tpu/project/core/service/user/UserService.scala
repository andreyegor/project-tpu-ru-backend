package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.{LimitedString, SafeString}
import ru.tpu.project.core.domain.error.{AppError, RepositoryError}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.usecase.dto.{DtoUserUpdate, DtoUserUpdateMeta}
import ru.tpu.project.http.dto.{UpdateProfileMetaRequest, UserResponse}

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
            RepositoryError.NotFound("User not found"): AppError
          )

          roles <- userRepo.getUserRoles(userId).leftWiden[AppError]

          // Чтоб лишний раз не дёргать репозиторий
          studentOpt <- if (roles.contains(RoleName.Student))
            userRepo.getStudent(userId).leftWiden[AppError]
          else
            EitherT.pure[F, AppError](None)

        } yield
          UserResponse(
            userId = user.userId,
            profilePicture = user.profilePicture,
            capabilities = user.capabilities,
            meta = user.meta,
            student = studentOpt,
            roles = roles
          )

      override def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit] =
        for {
          userOpt <- userRepo.find(userId).leftWiden[AppError]
          user <- EitherT.fromOption[F](
            userOpt,
            RepositoryError.NotFound("User not found"): AppError
          )

          updateDto = DtoUserUpdate(
            userID = userId,
            email = Option(user.email),
            meta = Some(DtoUserUpdateMeta(
              firstName = Option(LimitedString.trust[1,128](user.meta.firstName.value)),
              lastName = Option(LimitedString.trust[1,128](user.meta.lastName.value)),
              // Если пришел None - старое значение из базы.
              bio = updateReq.bio.orElse(Option(SafeString.trust[0,512](user.meta.bio.value))),
              skills = updateReq.skills.orElse(Option(SafeString.trust[0,256](user.meta.skills.value))),
              experience = updateReq.experience.orElse(Option(SafeString.trust[0,256](user.meta.experience.value)))
            ))
          )

          _ <- userRepo.createOrUpdate(updateDto).leftWiden[AppError].leftMap { err =>
            err
          }
        } yield ()