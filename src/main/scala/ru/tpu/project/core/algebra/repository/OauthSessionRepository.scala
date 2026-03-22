package ru.tpu.project.core.algebra.repository

import java.time.Instant

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session._
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.user.UserId

import cats.data.EitherT

trait OauthSessionRepository[F[_]]:
  def create(session: OauthLongTermSession): EitherT[F, RepositoryError, Int]
  def findLastActiveAndRevoke(
    hash: SessionRefreshTokenHash
  ): EitherT[F, RepositoryError, Option[OauthLongTermSession]]
  def findNewestOlderThanAndRevoke(
    days: Long,
    now: Instant
  ): EitherT[F, RepositoryError, List[(UserId, OauthLongTermSession)]]
  def findLastByUserId(userId: UserId): EitherT[F, RepositoryError, Option[OauthLongTermSession]]
