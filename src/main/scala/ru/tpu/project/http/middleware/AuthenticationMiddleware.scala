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
import ru.tpu.project.core.domain.user
import ru.tpu.project.core.domain.user.UserId

object AuthenticationMiddleware:
  def impl[F[_]: Concurrent](
    tokensBuilder: TokensBuilder[F],
    cookiesProvider: SecurityCookiesProvider
  ): Kleisli[[_] =>> OptionT[F, _], ContextRequest[F, UserId], Response[F]] => Kleisli[[_] =>> OptionT[F, _], Request[F], Response[F]] =
    val dsl = Http4sDsl[F]; import dsl.*
    val errMsg = ""

    val authUser: Kleisli[F, Request[F], Either[AuthorizationFailed, UserId]] =
      Kleisli { (req: Request[F]) =>
        (for {
          token <- EitherT.fromOption[F](
            cookiesProvider
              .findAccessCookie(req),
            AuthorizationFailed()
          )
          resp <- tokensBuilder
            .decodeAccessToken(token)
            .toRight(AuthorizationFailed(errMsg))
        } yield resp).value
      }

    val onFailure: AuthedRoutes[AuthorizationFailed, F] = Kleisli { _ =>
      val challenge = Challenge("Bearer", "protected", Map.empty)
      OptionT.liftF(Unauthorized(headers.`WWW-Authenticate`(challenge)))
    }

    AuthMiddleware(authUser, onFailure)
