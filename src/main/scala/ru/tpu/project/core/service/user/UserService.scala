package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.domain.user.roles.roop.Roop
import ru.tpu.project.core.domain.user.roles.teacher.Teacher
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdateMeta
import ru.tpu.project.http.dto.RoleUpdatePayload
import ru.tpu.project.http.dto.UpdateProfileMetaRequest
import ru.tpu.project.http.dto.UserResponse

trait UserService[F[_]]:
  def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse]
  def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit]
  def assignRole(adminId: UserId, targetId: UserId, roleNameStr: String, payload: RoleUpdatePayload): EitherT[F, AppError, Unit]
  def revokeRole(adminId: UserId, targetId: UserId, roleNameStr: String): EitherT[F, AppError, Unit]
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

      private def ensureCanManageRoles(adminId: UserId): EitherT[F, AppError, Unit] =
        for {
          caps <- userRepo.findCapabilities(adminId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanManageRoles),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage roles"): AppError
          )
        } yield ()

      override def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse] =
        for {
          user <- ensureUserExists(userId)
        } yield UserResponse.fromUser(user)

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

      override def assignRole(adminId: UserId, targetId: UserId, roleNameStr: String, payload: RoleUpdatePayload): EitherT[F, AppError, Unit] = {
        for {
          adminCaps <- userRepo.findCapabilities(adminId).leftWiden[AppError]
          _ <- ensureCanManageRoles(adminId)
          _ <- ensureUserExists(targetId)
          newRole <- EitherT.fromEither[F](buildRoleInstance(targetId, roleNameStr, payload))

          _ <- userRepo.createOrUpdateRole(newRole).leftWiden[AppError]
        } yield ()
      }

      override def revokeRole(adminId: UserId, targetId: UserId, roleNameStr: String): EitherT[F, AppError, Unit] = {
        for {
          _ <- ensureCanManageRoles(adminId)
          _ <- ensureUserExists(targetId)
          _ <- EitherT.cond[F](
            !(adminId == targetId && roleNameStr.toLowerCase == "admin"),
            (),
            ValidationError.Invalid("ADMIN_SUICIDE", "You cannot revoke your own administrator capabilities"): AppError
          )
          payload = RoleUpdatePayload()
          role <- EitherT.fromEither[F](buildRoleInstance(targetId, roleNameStr, payload))

          _ <- userRepo.deleteRole(role).leftWiden[AppError]

        } yield ()
      }

      private def buildRoleInstance(
        targetId: UserId,
        roleNameStr: String,
        payload: RoleUpdatePayload
      ): Either[AppError, Role] = {

        roleNameStr.toLowerCase match {
          case "student" | "default" =>
            Left(ValidationError.Invalid(
              "AUTO_MANAGED",
              s"Role '$roleNameStr' is managed automatically by the system and cannot be set manually"
            ))

          case "mentor" =>
            Right(Mentor(targetId, payload.schools.getOrElse(Set.empty)))

          case "teacher" =>
            Right(Teacher(targetId, payload.schools.getOrElse(Set.empty)))

          case "admin" =>
            Right(Admin(targetId, payload.schools.getOrElse(Set.empty)))

          case "moderator" =>
            Right(Moderator(targetId, payload.schools.getOrElse(Set.empty)))

          case "curator" =>
            Right(Curator(targetId, payload.schools.getOrElse(Set.empty)))

          case "roop" =>
            Right(Roop(targetId, payload.schools.getOrElse(Set.empty)))

          case _ =>
            Left(ValidationError.Invalid("ROLE_NOT_FOUND", s"Role '$roleNameStr' not found"))
        }
      }
