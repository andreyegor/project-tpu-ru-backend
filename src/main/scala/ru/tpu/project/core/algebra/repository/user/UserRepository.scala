package ru.tpu.project.core.algebra.repository.user
import cats.data.EitherT

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user.*
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

trait UserRepository[F[_]]:
  def createOrUpdate(u: DtoUserUpdate): EitherT[F, RepositoryError, Int]
  def find(u: UserId): EitherT[F, RepositoryError, Option[User]]
  def find(query: String, offset: Int, limit: Int): EitherT[F, RepositoryError, FindUserPayload]
  def createOrUpdateRole[R <: Role](r: Role): EitherT[F, RepositoryError, Int]
  def deleteRole(r: Role): EitherT[F, RepositoryError, Int]
  def updateExcludedCapabilities(
    userId: UserId,
    excluded: Set[UserCapability]
  ): EitherT[F, RepositoryError, Int]
  def findCapabilities(u: UserId): EitherT[F, RepositoryError, Set[UserCapability]]
  def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[F, RepositoryError, Int]
