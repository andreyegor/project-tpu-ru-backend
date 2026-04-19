package ru.tpu.project.http.routes.auth

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all._
import io.circe.generic.auto._
import org.http4s._
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._
import sttp.tapir.server.http4s.Http4sServerInterpreter

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.algebra.http.SecurityCookiesProvider
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.ErrorPayload
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.session.SessionRefreshToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.auth.AuthService
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.openapi.OpenApiCommon._

import AuthErrors.loginErrorOutput
import AuthErrors.logoutErrorOutput
import AuthErrors.refreshErrorOutput
import AuthOpenApiSchemas.CodeReq

object AuthRoutes:

  private val accessCookieInput =
    cookie[Option[SessionAccessToken]]("accessToken")

  private val refreshCookieInput =
    cookie[Option[SessionRefreshToken]]("refreshToken")

  private val setAccessCookieOutput =
    sttp.tapir.header[String]("Set-Cookie: accessToken=")

  private val setRefreshCookieOutput =
    sttp.tapir.header[String]("Set-Cookie: refreshToken=")

  private val loginPublicEndpoint = endpoint.post
    .in("auth")
    .in("login")
    .in(jsonBody[CodeReq])
    .out(setAccessCookieOutput)
    .out(setRefreshCookieOutput)
    .errorOut(loginErrorOutput)

  private val refreshPublicEndpoint = endpoint.post
    .in("auth")
    .in("refresh")
    .in(accessCookieInput)
    .in(refreshCookieInput)
    .out(setAccessCookieOutput)
    .out(setRefreshCookieOutput)
    .errorOut(refreshErrorOutput)

  private val logoutPublicEndpoint = endpoint.post
    .in("auth")
    .in("logout")
    .in(accessCookieInput)
    .in(refreshCookieInput)
    .out(setAccessCookieOutput)
    .out(setRefreshCookieOutput)
    .errorOut(logoutErrorOutput)

  private val statusAuthedEndpoint = endpoint.get
    .in("auth")
    .in("status")
    .out(jsonBody[UserIDResp])
    .errorOut(statusCode.and(jsonBody[ErrorPayload]))

  def publicEndpoints: List[AnyEndpoint] =
    List(loginPublicEndpoint, refreshPublicEndpoint, logoutPublicEndpoint).map(_.tag("auth"))

  def authedEndpoints: List[AnyEndpoint] = 
    List(statusAuthedEndpoint).map(_.tag("auth"))

  private def tokenHeaders(
    cce: SecurityCookiesProvider,
    tokens: (SessionAccessToken, SessionRefreshToken)
  ): (String, String) =
    val accessCookie = cce.createAccessCookie(tokens._1)
    val refreshCookie = cce.createRefreshCookie(tokens._2)
    (accessCookie.toString, refreshCookie.toString)

  private def clearTokenHeaders(cce: SecurityCookiesProvider): (String, String) =
    (cce.deleteAccesCookie.toString, cce.deleteRefreshCookie.toString)

  def public[F[_]: Async](
    alg: AuthService[F],
    cce: SecurityCookiesProvider
  ): HttpRoutes[F] =
    val login = loginPublicEndpoint
      .serverLogic { req =>
        alg
          .login(req.code, req.codeVerifier)
          .value
          .map(_.leftMap(appErrorToTapir).map(tokens => tokenHeaders(cce, tokens)))
      }

    val refresh = refreshPublicEndpoint
      .serverLogic { case (_, refreshTokenValue) =>
        val action =
          for {
            tokenValue <- EitherT.fromOption[F](
              refreshTokenValue,
              AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
            )
            tokens <- alg.refresh(tokenValue)
          } yield tokenHeaders(cce, tokens)

        action.value.map(_.leftMap(appErrorToTapir))
      }

    val logout = logoutPublicEndpoint
      .serverLogic { case (_, refreshTokenValue) =>
        val action =
          for {
            tokenValue <- EitherT.fromOption[F](
              refreshTokenValue,
              AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
            )
            _ <- alg.logout(tokenValue)
          } yield clearTokenHeaders(cce)

        action.value.map(_.leftMap(appErrorToTapir))
      }

    Http4sServerInterpreter[F]().toRoutes(List(login, refresh, logout))

  def authed[F[_]: Async](
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val statusServer = statusAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogicSuccess { userID => (_: Unit) =>
        UserIDResp(userID).pure[F]
      }

    Http4sServerInterpreter[F]().toRoutes(statusServer)

  case class UserIDResp(userID: UserId)
