package ru.tpu.project.http.routes.user

import UserErrors.assignRoleErrorOutput
import UserErrors.getUserErrorOutput
import UserErrors.revokeRoleErrorOutput
import UserErrors.updateProfileErrorOutput
import cats.effect.Async
import cats.syntax.all._
import io.circe.Decoder
import io.circe.generic.auto._
import org.http4s._
import org.http4s.dsl.Http4sDsl
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.service.user.RoleResponceUpdate
import ru.tpu.project.core.service.user.RoleResponceUpdate._
import ru.tpu.project.core.service.user.UpdateProfileMetaRequest
import ru.tpu.project.core.service.user.UserResponse
import ru.tpu.project.core.service.user.UserService
import ru.tpu.project.http.openapi.OpenApiCommon.appErrorToTapir
import sttp.model.StatusCode
import sttp.tapir._
import sttp.tapir.AnyEndpoint
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._
import sttp.tapir.server.http4s.Http4sServerInterpreter

object UserRoutes:
  private val getUserByIdEndpoint = endpoint.get
    .in("users")
    .in(path[Int]("targetId"))
    .out(jsonBody[UserResponse].description("Профиль пользователя. Поле roles содержит структуры разных ролей."))
    .errorOut(getUserErrorOutput)

  private val getMeEndpoint = endpoint.get
    .in("users")
    .in("me")
    .out(jsonBody[UserResponse].description("Профиль текущего пользователя. Поле roles содержит структуры разных ролей."))
    .errorOut(getUserErrorOutput)

  private val updateProfileEndpoint = endpoint.patch
    .in("users")
    .in("me")
    .in(jsonBody[UpdateProfileMetaRequest].description("Поля профиля для частичного обновления"))
    .out(statusCode(StatusCode.Ok).description("Профиль обновлен"))
    .errorOut(updateProfileErrorOutput)

  private val assignRoleEndpoint = endpoint.put
    .in("users")
    .in(path[Int]("targetId"))
    .in("roles")
    .in(path[String]("roleName"))
    .in(jsonBody[RoleResponceUpdate].description("Тело запроса зависит от роли (oneOf: Admin/Curator/Default/Mentor/Moderator/Roop/Student/Teacher)."))
    .out(statusCode(StatusCode.NoContent).description("Роль назначена"))
    .errorOut(assignRoleErrorOutput)

  private val revokeRoleEndpoint = endpoint.delete
    .in("users")
    .in(path[Int]("targetId"))
    .in("roles")
    .in(path[String]("roleName"))
    .out(statusCode(StatusCode.NoContent).description("Роль отозвана"))
    .errorOut(revokeRoleErrorOutput)

  def publicEndpoints: List[AnyEndpoint] =
    List(
      getUserByIdEndpoint,
      getMeEndpoint,
      updateProfileEndpoint,
      assignRoleEndpoint,
      revokeRoleEndpoint
    ).map(_.tag("user"))

  def authed[F[_]: Async](userService: UserService[F]): AuthedRoutes[UserId, F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    val getMeAuthedEndpoint = endpoint.get
      .in("users")
      .in("me")
      .out(jsonBody[UserResponse].description("Профиль текущего пользователя"))
      .errorOut(getUserErrorOutput)

    val updateProfileAuthedEndpoint = endpoint.patch
      .in("users")
      .in("me")
      .in(jsonBody[UpdateProfileMetaRequest].description("Поля профиля для частичного обновления"))
      .out(statusCode(StatusCode.Ok).description("Профиль обновлен"))
      .errorOut(updateProfileErrorOutput)

    val assignRoleAuthedEndpoint = endpoint.put
      .in("users")
      .in(path[Int]("targetId"))
      .in("roles")
      .in(path[String]("roleName"))
      .in(jsonBody[RoleResponceUpdate].description("Тело запроса зависит от роли (oneOf: Admin/Curator/Default/Mentor/Moderator/Roop/Student/Teacher)."))
      .out(statusCode(StatusCode.NoContent).description("Роль назначена"))
      .errorOut(assignRoleErrorOutput)

    val revokeRoleAuthedEndpoint = endpoint.delete
      .in("users")
      .in(path[Int]("targetId"))
      .in("roles")
      .in(path[String]("roleName"))
      .out(statusCode(StatusCode.NoContent).description("Роль отозвана"))
      .errorOut(revokeRoleErrorOutput)

    AuthedRoutes.of { authedReq =>
      val userId = authedReq.context

      val getMeServer = getMeAuthedEndpoint.serverLogic { (_: Unit) =>
        userService
          .getUserProfile(userId)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

      val updateProfileServer = updateProfileAuthedEndpoint.serverLogic { (payload: UpdateProfileMetaRequest) =>
        userService
          .updateProfileMeta(userId, payload)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

      val assignRoleServer = assignRoleAuthedEndpoint.serverLogic { (input: (Int, String, RoleResponceUpdate)) =>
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

      val revokeRoleServer = revokeRoleAuthedEndpoint.serverLogic { (input: (Int, String)) =>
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

      val authedTapirRoutes = Http4sServerInterpreter[F]().toRoutes(
        List(getMeServer, updateProfileServer, assignRoleServer, revokeRoleServer)
      )

      authedTapirRoutes.run(authedReq.req).getOrElseF(NotFound())
    }

  def public[F[_]: Async](userService: UserService[F]): HttpRoutes[F] =
    val getUserPublicEndpoint = endpoint.get
      .in("users")
      .in(path[Int]("userId"))
      .out(jsonBody[UserResponse].description("Профиль пользователя. Поле roles содержит структуры разных ролей."))
      .errorOut(getUserErrorOutput)

    val getUserPublicServer = getUserPublicEndpoint.serverLogic:
      (userId: Int) =>
        userService
          .getUserProfile(UserId(userId))
          .value
              .map(_.leftMap(appErrorToTapir))

    Http4sServerInterpreter[F]().toRoutes(List(getUserPublicServer))