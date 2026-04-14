package ru.tpu.project.http.middleware

import cats.data.EitherT
import cats.data.Kleisli
import cats.data.OptionT
import cats.effect.Concurrent
import org.http4s._
import org.http4s.dsl.Http4sDsl
import org.http4s.server.AuthMiddleware

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.algebra.http.SecurityCookiesProvider
import ru.tpu.project.core.domain.error.AccessError.AuthorizationFailed
import ru.tpu.project.core.domain.user.UserId

object AuthenticationMiddleware:
  def impl[F[_]: Concurrent](
    tokensBuilder: TokensBuilder[F],
    cookiesProvider: SecurityCookiesProvider
  ) =
    val dsl = Http4sDsl[F]; import dsl.*
    val errMsg = ""

    val authUser: Kleisli[F, Request[F], Either[AuthorizationFailed, UserId]] =
      Kleisli { (req: Request[F]) =>
        (for {
          token <- EitherT.fromOption[F](
            cookiesProvider
              .findAccessCookie(req),
            AuthorizationFailed("AUTHORIZATION_FAILED", "Refresh token cookie is missing or invalid. Authorization failed")
          )
          resp <- tokensBuilder
            .decodeAccessToken(token)
            .toRight(AuthorizationFailed("AUTHORIZATION_FAILED", errMsg))
        } yield resp).value
      }

    val onFailure: AuthedRoutes[AuthorizationFailed, F] = Kleisli { _ =>
      val challenge = Challenge("Bearer", "protected", Map.empty)
      OptionT.liftF(Unauthorized(headers.`WWW-Authenticate`(challenge)))
    }

    AuthMiddleware(authUser, onFailure)
