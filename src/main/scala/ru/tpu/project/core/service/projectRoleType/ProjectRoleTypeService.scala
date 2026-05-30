package ru.tpu.project.core.service.projectRoleType

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.projectRoleType.ProjectRoleTypeRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{AppError, ValidationError}
import ru.tpu.project.core.domain.project.role.{ProjectRoleType, ProjectRoleTypeId}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait ProjectRoleTypeService[F[_]]:
  def createRoleType(adminId: UserId, payload: CreateProjectRoleTypeRequest): EitherT[F, AppError, ProjectRoleTypeId]
  def findAll(adminId: UserId): EitherT[F, AppError, List[ProjectRoleType]]
  def updateRoleType(adminId: UserId, req: UpdateProjectRoleTypeRequest): EitherT[F, AppError, Unit]
  def deleteRoleType(adminId: UserId, id: ProjectRoleTypeId): EitherT[F, AppError, Unit]

object ProjectRoleTypeService:
  def impl[F[_]: Sync](
                        roleTypeRepo: ProjectRoleTypeRepository[F],
                        userRepo: UserRepository[F]
                      ): ProjectRoleTypeService[F] = new ProjectRoleTypeService[F]:

    private def checkCanManageRoleTypes(userId: UserId): EitherT[F, AppError, Unit] =
      for {
        caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
        _ <- EitherT.cond[F](
          caps.contains(UserCapability.CanManageProjectRoleTypes), // Нужно добавить этот Capability!
          (),
          ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage project role types"): AppError
        )
      } yield ()

    override def createRoleType(adminId: UserId, payload: CreateProjectRoleTypeRequest): EitherT[F, AppError, ProjectRoleTypeId] =
      for {
        _ <- checkCanManageRoleTypes(adminId)
        newId = ProjectRoleTypeId.random
        newRoleType = ProjectRoleType(newId, SafeString.trust(payload.name))
        _ <- roleTypeRepo.create(newRoleType).leftWiden[AppError]
      } yield newId

    override def findAll(adminId: UserId): EitherT[F, AppError, List[ProjectRoleType]] =
      for {
        list <- roleTypeRepo.findAll().leftWiden[AppError]
      } yield list

    override def updateRoleType(adminId: UserId, req: UpdateProjectRoleTypeRequest): EitherT[F, AppError, Unit] =
      for {
        _ <- checkCanManageRoleTypes(adminId)
        updatedRoleType = ProjectRoleType(req.id, SafeString.trust(req.name))
        _ <- roleTypeRepo.update(updatedRoleType).leftWiden[AppError]
      } yield ()

    override def deleteRoleType(adminId: UserId, id: ProjectRoleTypeId): EitherT[F, AppError, Unit] =
      for {
        _ <- checkCanManageRoleTypes(adminId)
        _ <- roleTypeRepo.delete(id).leftWiden[AppError]
      } yield ()
