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
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.default.Default
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.domain.user.roles.roop.Roop
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.teacher.Teacher
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdateMeta
import ru.tpu.project.http.dto.RoleUpdatePayload
import ru.tpu.project.http.dto.UpdateProfileMetaRequest
import ru.tpu.project.http.dto.UserResponse

trait UserService[F[_]]:
  def getUserProfile(userId: UserId): EitherT[F, AppError, UserResponse]
  def updateProfileMeta(userId: UserId, updateReq: UpdateProfileMetaRequest): EitherT[F, AppError, Unit]
  def assignRole(adminId: UserId, targetId: UserId, roleName: RoleName, payload: RoleUpdatePayload): EitherT[F, AppError, Unit]
  def revokeRole(adminId: UserId, targetId: UserId, roleName: RoleName): EitherT[F, AppError, Unit]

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

      override def assignRole(adminId: UserId, targetId: UserId, roleName: RoleName, payload: RoleUpdatePayload): EitherT[F, AppError, Unit] = {
        for {
          _ <- EitherT.cond[F](
            !Role.isManagedAutomatically(roleName),
            (),
            ValidationError.Invalid("AUTO_MANAGED", s"Role '${roleName.name}' is managed automatically by the system and cannot be set manually"): AppError
          )
          admin <- ensureUserExists(adminId)
          _ <- EitherT.cond[F](
            admin.capabilities.contains(UserCapability.CanManageRoles),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage roles"): AppError
          )
          target <- ensureUserExists(targetId)

          role <- EitherT.fromEither[F](buildRoleInstance(targetId, roleName, payload))

          _ <- userRepo.createOrUpdateRole(role).leftWiden[AppError]
        } yield ()
      }

      override def revokeRole(adminId: UserId, targetId: UserId, roleName: RoleName): EitherT[F, AppError, Unit] = {
        for {
          _ <- EitherT.cond[F](
            !Role.isManagedAutomatically(roleName),
            (),
            ValidationError.Invalid("AUTO_MANAGED", s"Role '${roleName.name}' is managed automatically by the system and cannot be set manually"): AppError
          )
          admin <- ensureUserExists(adminId)
          _ <- ensureUserExists(targetId)
          _ <- EitherT.cond[F](
            admin.capabilities.contains(UserCapability.CanManageRoles),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage roles"): AppError
          )
          _ <- EitherT.cond[F](
            !(adminId == targetId && roleName == RoleName.Admin),
            (),
            ValidationError.Invalid("ADMIN_SUICIDE", "You cannot revoke your own administrator capabilities"): AppError
          )

          _ <- userRepo.deleteRoleByName(targetId, roleName).leftWiden[AppError]

        } yield ()
      }

      private def buildRoleInstance(
        targetId: UserId,
        roleName: RoleName,
        payload: RoleUpdatePayload
      ): Either[AppError, Role] = {
        (roleName, payload) match {
          case (RoleName.Admin, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Admin(targetId, p.schools))

          case (RoleName.Curator, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Curator(targetId, p.schools))

          case (RoleName.Default, p: RoleUpdatePayload.EmptyPayload) =>
            Right(Default(targetId))

          case (RoleName.Mentor, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Mentor(targetId, p.schools))

          case (RoleName.Moderator, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Moderator(targetId, p.schools))

          case (RoleName.Roop, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Roop(targetId, p.schools))

          case (RoleName.Student, p: RoleUpdatePayload.StudentDataPayload) =>
            Right(Student(targetId, p.course, p.school, p.meta))

          case (RoleName.Teacher, p: RoleUpdatePayload.SchoolsPayload) =>
            Right(Teacher(targetId, p.schools))

          case _ =>
            Left(ValidationError.Invalid("PAYLOAD_MISMATCH", "Invalid payload for this role"))
        }
      }
