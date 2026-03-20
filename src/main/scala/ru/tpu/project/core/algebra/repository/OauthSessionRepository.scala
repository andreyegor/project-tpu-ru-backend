package ru.tpu.project.core.algebra.repository

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session._
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession

trait OauthSessionRepository[F[_]]:
  def create(session: OauthLongTermSession): EitherT[F, RepositoryError, Int]
  def findLastActiveAndRevoke(
    hash: SessionRefreshTokenHash
  ): EitherT[F, RepositoryError, Option[OauthLongTermSession]]
