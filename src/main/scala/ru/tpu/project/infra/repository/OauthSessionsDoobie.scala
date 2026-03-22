package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import doobie._
import doobie.implicits._
import doobie.postgres.implicits._

import java.time.Instant

import ru.tpu.project.core.algebra.repository.OauthSessionRepository
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session.SessionRefreshTokenHash
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.user.UserId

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

      override def findNewestOlderThanAndRevoke(
        days: Long,
        now: Instant
      ): EitherT[F, RepositoryError, List[(UserId, OauthLongTermSession)]] =
        runDoobie(
          for {
            sessions <- sql"""
              SELECT DISTINCT ON (user_id) session_id, user_id, encrypted_token, issued_at, expires_at, is_revoked
              FROM oauth_sessions
              WHERE is_revoked = false
              AND issued_at <= ${now.minusSeconds(days * 24 * 60 * 60)}
              ORDER BY user_id, issued_at DESC
            """
              .query[(Int, OauthLongTermSession)]
              .to[List]
            _ <- sql"""
              UPDATE oauth_sessions
              SET is_revoked = true
              WHERE user_id IN (
                SELECT DISTINCT ON (user_id) user_id
                FROM oauth_sessions
                WHERE is_revoked = false
                AND issued_at <= ${now.minusSeconds(days * 24 * 60 * 60)}
                ORDER BY user_id, issued_at DESC
              )
              AND is_revoked = false
            """
              .update
              .run
          } yield sessions.map { case (uid, session) => (UserId(uid), session) }
        )

      override def findLastByUserId(userId: UserId): EitherT[F, RepositoryError, Option[OauthLongTermSession]] =
        runDoobie(
          sql"""
            SELECT session_id, user_id, encrypted_token, issued_at, expires_at, is_revoked
            FROM oauth_sessions
            WHERE user_id = ${userId.value}
            AND is_revoked = false
            ORDER BY issued_at DESC
            LIMIT 1
          """
            .query[OauthLongTermSession]
            .option
        )
    }
