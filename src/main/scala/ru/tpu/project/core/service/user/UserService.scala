package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user.UserId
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

          studentOptEither <- EitherT.right[AppError](
            userRepo.getStudent(userId).value
          )
          updatedUser = studentOptEither match {
            case Right(Some(student)) => user.copy(roles = user.roles + student)
            case _ => user
          }
        } yield UserResponse.fromUser(updatedUser)
