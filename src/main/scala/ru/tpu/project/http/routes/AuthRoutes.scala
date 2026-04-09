package ru.tpu.project.http.routes

import cats.data.EitherT
import cats.effect.Concurrent
import cats.syntax.all._
import io.circe.generic.auto._
import org.http4s._
import org.http4s.circe.CirceEntityEncoder._
import org.http4s.dsl.Http4sDsl

import ru.tpu.project.core.algebra.http.SecurityCookiesProvider
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.session.SessionRefreshToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.http.AppHttpHandler._
import ru.tpu.project.core.service.auth.AuthService

object AuthRoutes:
  def public[F[_]: Concurrent](
    alg: AuthService[F],
    cce: SecurityCookiesProvider
  ): HttpRoutes[F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    def createTokenResponse(
      tokens: (SessionAccessToken, SessionRefreshToken)
    ): F[Response[F]] =
      val accessCookie = cce.createAccessCookie(tokens._1)
      val refreshCookie = cce.createRefreshCookie(tokens._2)
      Ok().map(_.addCookie(accessCookie).addCookie(refreshCookie))

    case class CodeReq(code: String, codeVerifier: String)
    HttpRoutes
      .of[F] {
        case req @ POST -> Root / "auth" / "login" =>
          req.decodeAndHandle[CodeReq](c =>
            alg.login(c.code, c.codeVerifier).map(createTokenResponse)
          )(
            EitherT.leftT[F, F[Response[F]]](ValidationError.Invalid("INVALID_REQ", "Empty request body"))
          )

        case req @ POST -> Root / "auth" / "refresh" =>
          handleAppError(
            for {
              refreshToken <- EitherT.fromOption[F](
                cce.findRefreshCookie(req),
                AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
              )
              tokens <- alg.refresh(refreshToken)
            } yield createTokenResponse(tokens)
          )

        // TODO удалять access даже если не найден рефреш
        case req @ POST -> Root / "auth" / "logout" =>
          handleAppError(
            for {
              token <- EitherT.fromOption[F](
                cce.findRefreshCookie(req),
                AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
              )
              _ <- alg.logout(token)
            } yield
              Ok().map(
                _.addCookie(cce.deleteAccesCookie).addCookie(
                  cce.deleteRefreshCookie
                )
              )
          )
      }

  def authed[F[_]: Concurrent]: AuthedRoutes[UserId, F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*
    AuthedRoutes
      .of { case GET -> Root / "auth" / "status" as userID =>
        Ok(UserIDResp(userID))
      }

  case class UserIDResp(userID: UserId)
