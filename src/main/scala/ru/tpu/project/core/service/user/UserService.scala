package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.http.dto.UserResponse

trait UserService[F[_]]:
  def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse]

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
          totalCapabilities = roles.flatMap(_.role.capabilities)

          // Чтоб лишний раз не дёргать репозиторий
          studentOpt <- if (roles.contains(RoleName.Student))
            userRepo.getStudent(userId).leftWiden[AppError]
          else
            EitherT.pure[F, AppError](None)

        } yield
          UserResponse(
            userId = user.userId,
            profilePicture = user.profilePicture,
            capabilities = totalCapabilities,
            meta = user.meta,
            student = studentOpt,
            roles = roles
          )
