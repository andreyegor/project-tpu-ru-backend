package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.user.UserRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdateMeta

trait UserService[F[_]]:
  def findUsersCards(query: String, offset: Int, limit: Int): EitherT[F, AppError, FindUserCardResponse]
  def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse]
  def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit]
  def assignRole(adminId: UserId, role: Role): EitherT[F, AppError, Unit]
  def revokeRole(adminId: UserId, targetId: UserId, Role: RoleObject): EitherT[F, AppError, Unit]

object UserService:
  def impl[F[_]: Sync](userRepo: UserRepository[F]): UserService[F] =
    new UserService[F]:

      private def ensureUserExists(userId: UserId): EitherT[F, AppError, User] =
        for {
          userOpt <- userRepo.find(userId).leftWiden[AppError]
          user <- EitherT.fromOption[F](
            userOpt,
            RepositoryError.NotFound("USER_NOT_FOUND", "User not found"): AppError
          )
        } yield user

      override def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse] =
        for {
          user <- ensureUserExists(userId)
        } yield UserResponse.fromUser(user)

      override def findUsersCards(
        query: String,
        offset: Int,
        limit: Int
      ): EitherT[F, AppError, FindUserCardResponse] =
        userRepo
          .find(query, offset, limit)
          .leftWiden[AppError]
          .map(u =>
            FindUserCardResponse(
              u.users.map(UserCard.fromUser),
              u.total,
              u.offset,
              u.limit
            )
          )

      override def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit] =
        for {
          user <- ensureUserExists(userId)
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

          _ <- userRepo.createOrUpdate(updateDto).leftWiden[AppError]
        } yield ()

      override def assignRole(adminId: UserId, role: Role): EitherT[F, AppError, Unit] =
        for {
          _ <- EitherT.cond[F](
            !role.typeMeta.managedAutomatically,
            (),
            ValidationError.Invalid("AUTO_MANAGED", s"Role '${role.typeMeta.name}' is managed automatically by the system and cannot be set manually"): AppError
          )
          admin <- ensureUserExists(adminId)
          _ <- EitherT.cond[F](
            admin.capabilities.contains(UserCapability.CanManageRoles),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage roles"): AppError
          )
          _ <- ensureUserExists(role.userId)
          _ <- userRepo.createOrUpdateRole(role).leftWiden[AppError]
        } yield ()

      override def revokeRole(adminId: UserId, targetId: UserId, role: RoleObject): EitherT[F, AppError, Unit] =
        for {
          _ <- EitherT.cond[F](
            !role.managedAutomatically,
            (),
            ValidationError.Invalid("AUTO_MANAGED", s"Role '${role.name}' is managed automatically by the system and cannot be set manually"): AppError
          )
          admin <- ensureUserExists(adminId)
          _ <- ensureUserExists(targetId)
          _ <- EitherT.cond[F](
            admin.capabilities.contains(UserCapability.CanManageRoles),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage roles"): AppError
          )
          _ <- EitherT.cond[F](
            !(adminId == targetId && role == Admin),
            (),
            ValidationError.Invalid("ADMIN_SUICIDE", "You cannot revoke your own administrator capabilities"): AppError
          )

          _ <- userRepo.deleteRole(targetId, role).leftWiden[AppError]

        } yield ()
