package ru.tpu.project.http.routes.auth

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all._
import io.circe.generic.auto._
import org.http4s._
import sttp.apispec.openapi.circe.yaml._
import sttp.model.Header
import sttp.tapir._
import sttp.tapir.docs.openapi.OpenAPIDocsInterpreter
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._
import sttp.tapir.server.http4s.Http4sServerInterpreter

import ru.tpu.project.core.algebra.http.SecurityCookiesProvider
import ru.tpu.project.core.domain.error.AccessError
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.session.SessionRefreshToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.auth.AuthService
import ru.tpu.project.http.openapi.OpenApiCommon._
import ru.tpu.project.http.openapi.OpenApiHeader

import AuthErrors.loginErrorOutput
import AuthErrors.logoutErrorOutput
import AuthErrors.refreshErrorOutput
import AuthOpenApiSchemas.CodeReq

object AuthRoutes:
  private val RefreshCookieName = "refreshToken"

  private val loginEndpoint = endpoint.post
    .in("auth")
    .in("login")
    .in(jsonBody[CodeReq])
    .out(AuthOpenApiSchemas.successWithCookies)
    .errorOut(loginErrorOutput)

  private val refreshEndpoint = endpoint.post
    .in("auth")
    .in("refresh")
    .in(cookie[Option[String]](RefreshCookieName))
    .out(AuthOpenApiSchemas.successWithCookies)
    .errorOut(refreshErrorOutput)

  private val logoutEndpoint = endpoint.post
    .in("auth")
    .in("logout")
    .in(cookie[Option[String]](RefreshCookieName))
    .out(AuthOpenApiSchemas.successWithCookies)
    .errorOut(logoutErrorOutput)

  private val statusEndpoint = endpoint.get
    .in("auth")
    .in("status")
    .out(jsonBody[UserIDResp])

  def publicEndpoints: List[AnyEndpoint] =
    List(loginEndpoint, refreshEndpoint, logoutEndpoint).map(_.tag("auth"))

  def openApiYaml: String =
    OpenAPIDocsInterpreter()
      .toOpenAPI(publicEndpoints, OpenApiHeader.Title, OpenApiHeader.Version)
      .toYaml

  private def tokenHeaders(
    cce: SecurityCookiesProvider,
    tokens: (SessionAccessToken, SessionRefreshToken)
  ): List[Header] =
    val accessCookie = cce.createAccessCookie(tokens._1)
    val refreshCookie = cce.createRefreshCookie(tokens._2)
    List(
      Header("Set-Cookie", accessCookie.toString),
      Header("Set-Cookie", refreshCookie.toString)
    )

  private def clearTokenHeaders(cce: SecurityCookiesProvider): List[Header] =
    List(
      Header("Set-Cookie", cce.deleteAccesCookie.toString),
      Header("Set-Cookie", cce.deleteRefreshCookie.toString)
    )

  def public[F[_]: Async](
    alg: AuthService[F],
    cce: SecurityCookiesProvider
  ): HttpRoutes[F] =
    val login = loginEndpoint
      .serverLogic { req =>
        alg
          .login(req.code, req.codeVerifier)
          .value
          .map(_.leftMap(appErrorToTapir).map(tokens => tokenHeaders(cce, tokens)))
      }

    val refresh = refreshEndpoint
      .serverLogic { refreshTokenValue =>
        val action =
          for {
            tokenValue <- EitherT.fromOption[F](
              refreshTokenValue,
              AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
            )
            tokens <- alg.refresh(SessionRefreshToken(tokenValue))
          } yield tokenHeaders(cce, tokens)

        action.value.map(_.leftMap(appErrorToTapir))
      }

    val logout = logoutEndpoint
      .serverLogic { refreshTokenValue =>
        val action =
          for {
            tokenValue <- EitherT.fromOption[F](
              refreshTokenValue,
              AccessError.Forbidden("INVALID_COOKIE", "Refresh token cookie is missing or invalid. Access Forbidden"): AppError
            )
            _ <- alg.logout(SessionRefreshToken(tokenValue))
          } yield clearTokenHeaders(cce)

        action.value.map(_.leftMap(appErrorToTapir))
      }

    Http4sServerInterpreter[F]().toRoutes(List(login, refresh, logout))

  def authed[F[_]: Async]: AuthedRoutes[UserId, F] =
    val dsl = new org.http4s.dsl.Http4sDsl[F] {}
    import dsl.*

    AuthedRoutes.of { authedReq =>
      val userID = authedReq.context

      val statusServer = statusEndpoint.serverLogicSuccess { (_: Unit) =>
        UserIDResp(userID).pure[F]
      }
      
      val authedTapirRoutes = Http4sServerInterpreter[F]().toRoutes(statusServer)

      authedTapirRoutes.run(authedReq.req).getOrElseF(NotFound())
    }

  case class UserIDResp(userID: UserId)
