package ru.tpu.project.http.routes.user

import cats.effect.Async
import cats.syntax.all._
import io.circe.Decoder
import io.circe.generic.auto._
import org.http4s._
import sttp.model.StatusCode
import sttp.tapir.AnyEndpoint
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.service.user.RoleResponceUpdate
import ru.tpu.project.core.service.user.RoleResponceUpdate._
import ru.tpu.project.core.service.user.UpdateProfileMetaRequest
import ru.tpu.project.core.service.user.UserResponse
import ru.tpu.project.core.service.user.UserService
import ru.tpu.project.http.common.TapirCommon._
import ru.tpu.project.http.middleware.AuthenticationMiddleware

import UserErrors.assignRoleAuthedErrorOutput
import UserErrors.getMeErrorOutput
import UserErrors.getUserErrorOutput
import UserErrors.revokeRoleAuthedErrorOutput
import UserErrors.updateProfileAuthedErrorOutput

object UserRoutes:
  private val accessCookieInput =
    cookie[Option[SessionAccessToken]]("accessToken")

  private val getUserByIdPublicEndpoint = endpoint.get
    .in("users")
    .in(path[Int]("targetId"))
    .out(jsonBody[UserResponse].description("Профиль пользователя. Поле roles содержит структуры разных ролей."))
    .errorOut(getUserErrorOutput)

  private val getMeAuthedEndpoint = endpoint.get
    .in("users")
    .in("me")
    .out(jsonBody[UserResponse].description("Профиль текущего пользователя. Поле roles содержит структуры разных ролей."))
    .errorOut(getMeErrorOutput)

  private val updateProfileAuthedEndpoint = endpoint.patch
    .in("users")
    .in("me")
    .in(jsonBody[UpdateProfileMetaRequest].description("Поля профиля для частичного обновления"))
    .out(statusCode(StatusCode.Ok).description("Профиль обновлен"))
    .errorOut(updateProfileAuthedErrorOutput)

  private val assignRoleAuthedEndpoint = endpoint.put
    .in("users")
    .in(path[Int]("targetId"))
    .in("roles")
    .in(path[String]("roleName"))
    .in(jsonBody[RoleResponceUpdate].description("Тело запроса зависит от роли (oneOf: Admin/Curator/Default/Mentor/Moderator/Roop/Student/Teacher)."))
    .out(statusCode(StatusCode.NoContent).description("Роль назначена"))
    .errorOut(assignRoleAuthedErrorOutput)

  private val revokeRoleAuthedEndpoint = endpoint.delete
    .in("users")
    .in(path[Int]("targetId"))
    .in("roles")
    .in(path[String]("roleName"))
    .out(statusCode(StatusCode.NoContent).description("Роль отозвана"))
    .errorOut(revokeRoleAuthedErrorOutput)

  def authedEndpoints: List[AnyEndpoint] =
    List(
      getMeAuthedEndpoint,
      updateProfileAuthedEndpoint,
      assignRoleAuthedEndpoint,
      revokeRoleAuthedEndpoint
    ).map(_.tag("user"))

  def publicEndpoints: List[AnyEndpoint] =
    List(getUserByIdPublicEndpoint).map(_.tag("user"))

  def routes[F[_]: Async](
    userService: UserService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val getUserPublicServer = getUserByIdPublicEndpoint.serverLogic: (userId: Int) =>
      userService
        .getUserProfile(UserId(userId))
        .value
        .map(_.leftMap(appErrorToTapir))

    val getMeServer = getMeAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (_: Unit) =>
        userService
          .getUserProfile(userId)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val updateProfileServer = updateProfileAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (payload: UpdateProfileMetaRequest) =>
        userService
          .updateProfileMeta(userId, payload)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val assignRoleServer = assignRoleAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (input: (Int, String, RoleResponceUpdate)) =>
        val (targetId, roleNameStr, payload) = input
        Role.fromName(roleNameStr) match
          case None =>
            Left(appErrorToTapir(ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role"))).pure[F]
          case Some(roleObj) if payload.role != roleObj =>
            Left(appErrorToTapir(ValidationError.Invalid("UNSUPPORTED_ROLE", "Unsupported role"))).pure[F]
          case Some(_) =>
            userService
              .assignRole(userId, payload.toRole(UserId(targetId)))
              .value
              .map(_.leftMap(appErrorToTapir))
      }

    val revokeRoleServer = revokeRoleAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (input: (Int, String)) =>
        val (targetId, roleNameStr) = input
        Role.fromName(roleNameStr) match
          case None =>
            Left(appErrorToTapir(ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role"))).pure[F]
          case Some(roleObj) =>
            userService
              .revokeRole(userId, UserId(targetId), roleObj)
              .value
              .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(
      List(getUserPublicServer, getMeServer, updateProfileServer, assignRoleServer, revokeRoleServer)
    )

  @deprecated("Use routes() instead", "")
  def authed[F[_]: Async](
    userService: UserService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val getMeServer = getMeAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (_: Unit) =>
        userService
          .getUserProfile(userId)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val updateProfileServer = updateProfileAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (payload: UpdateProfileMetaRequest) =>
        userService
          .updateProfileMeta(userId, payload)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val assignRoleServer = assignRoleAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (input: (Int, String, RoleResponceUpdate)) =>
        val (targetId, roleNameStr, payload) = input
        Role.fromName(roleNameStr) match
          case None =>
            Left(appErrorToTapir(ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role"))).pure[F]
          case Some(roleObj) if payload.role != roleObj =>
            Left(appErrorToTapir(ValidationError.Invalid("UNSUPPORTED_ROLE", "Unsupported role"))).pure[F]
          case Some(_) =>
            userService
              .assignRole(userId, payload.toRole(UserId(targetId)))
              .value
              .map(_.leftMap(appErrorToTapir))
      }

    val revokeRoleServer = revokeRoleAuthedEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { userId => (input: (Int, String)) =>
        val (targetId, roleNameStr) = input
        Role.fromName(roleNameStr) match
          case None =>
            Left(appErrorToTapir(ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role"))).pure[F]
          case Some(roleObj) =>
            userService
              .revokeRole(userId, UserId(targetId), roleObj)
              .value
              .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(
      List(getMeServer, updateProfileServer, assignRoleServer, revokeRoleServer)
    )

  @deprecated("Use routes() instead", "")
  def public[F[_]: Async](userService: UserService[F]): HttpRoutes[F] =
    val getUserPublicServer = getUserByIdPublicEndpoint.serverLogic: (userId: Int) =>
      userService
        .getUserProfile(UserId(userId))
        .value
        .map(_.leftMap(appErrorToTapir))

    serverInterpreter[F].toRoutes(List(getUserPublicServer))
