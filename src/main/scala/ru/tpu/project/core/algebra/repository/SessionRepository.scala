package ru.tpu.project.core.algebra.repository

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session._
import ru.tpu.project.core.domain.user.UserId

trait SessionRepository[F[_]]:
  def create(session: Session): EitherT[F, RepositoryError, Int]
  def revokeAll(
    userId: UserId
  ): EitherT[F, RepositoryError, Int] // например, при logout
  def findAndRevoke(
    hash: SessionRefreshTokenHash
  ): EitherT[F, RepositoryError, Option[Session]]
