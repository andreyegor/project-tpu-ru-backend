package ru.tpu.project.core.algebra.repository

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session._
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession

import cats.data.EitherT

trait OauthSessionRepository[F[_]]:
  def create(session: OauthLongTermSession): EitherT[F, RepositoryError, Int]
  def findLastActiveAndRevoke(
    hash: SessionRefreshTokenHash
  ): EitherT[F, RepositoryError, Option[OauthLongTermSession]]
