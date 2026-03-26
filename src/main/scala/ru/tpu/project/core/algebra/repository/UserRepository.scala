package ru.tpu.project.core.algebra.repository
import cats.data.EitherT

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user._
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.usecase.dto._

trait UserRepository[F[_]] {
  def createOrUpdate(u: DtoUserUpdate): EitherT[F, RepositoryError, Int]
  def find(u: UserId): EitherT[F, RepositoryError, Option[User]]
  def find(u: Set[UserId]): EitherT[F, RepositoryError, Set[User]]
  def createOrUpdateRole[R <: Role](r: Role): EitherT[F, RepositoryError, Int]
  def deleteRole[R <: Role](u: UserId): EitherT[F, RepositoryError, Int]
  def getRole[R <: Role](u: UserId): EitherT[F, RepositoryError, R]
  def updateExcludedCapabilities(
    userId: UserId,
    excluded: Set[UserCapability]
  ): EitherT[F, RepositoryError, Int]
  def findAllUserIds: EitherT[F, RepositoryError, List[UserId]]
  def getStudent(u: UserId): EitherT[F, RepositoryError, Option[Student]]
  def getUserRoles(userId: UserId): EitherT[F, RepositoryError, Set[RoleName]]
}
