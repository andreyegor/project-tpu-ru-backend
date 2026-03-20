package ru.tpu.project.infra.repository

import ru.tpu.project.core.algebra.repository.OauthSessionRepository
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session.SessionRefreshTokenHash
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession

import cats.data.EitherT
import cats.effect.Async
import doobie._
import doobie.implicits._
import doobie.postgres.implicits._

object OauthSessionsDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): OauthSessionRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new OauthSessionRepository[F] {
      override def create(session: OauthLongTermSession): EitherT[F, RepositoryError, Int] =
        runDoobie(sql"""
            INSERT INTO oauth_sessions (
            session_id, user_id, encrypted_token, issued_at, expires_at, is_revoked
            )
            VALUES (
            ${session.sessionId}, ${session.userId},
            ${session.encryptedToken}, ${session.issuedAt},
            ${session.expiresAt}, ${session.isRevoked}
            )
            """.update.run)

      override def findLastActiveAndRevoke(
        hash: SessionRefreshTokenHash
      ): EitherT[F, RepositoryError, Option[OauthLongTermSession]] =
        runDoobie(
          sql"""
            SELECT session_id, user_id, encrypted_token, issued_at, expires_at, is_revoked
            FROM oauth_sessions
            WHERE user_id = (
              SELECT user_id FROM sessions
              WHERE token_hash = ${hash.value} AND is_revoked = false
              ORDER BY issued_at DESC
              LIMIT 1
            )
            AND is_revoked = false
            ORDER BY issued_at DESC
            LIMIT 1
          """
            .query[OauthLongTermSession]
            .option
        )
    }
