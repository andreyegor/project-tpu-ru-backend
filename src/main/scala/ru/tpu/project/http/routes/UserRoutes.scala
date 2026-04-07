package ru.tpu.project.http.routes

import cats.effect.Concurrent
import io.circe.Decoder
import org.http4s._
import org.http4s.circe.CirceEntityEncoder._
import org.http4s.dsl.Http4sDsl

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.http.AppHttpHandler.decodeAndHandle
import ru.tpu.project.core.http.AppHttpHandler.handleAppError
import ru.tpu.project.core.service.user.UserService
import ru.tpu.project.http.dto.RoleUpdatePayload.EmptyPayload
import ru.tpu.project.http.dto.RoleUpdatePayload.SchoolsPayload
import ru.tpu.project.http.dto.RoleUpdatePayload.StudentDataPayload
import ru.tpu.project.http.dto._
import ru.tpu.project.http.dto.given

object UserRoutes:
  def authed[F[_]: Concurrent](userService: UserService[F]): AuthedRoutes[UserId, F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    AuthedRoutes.of {
      // userId из контекста авторизации
      case GET -> Root / "users" / "me" as userId =>
        handleAppError(
          userService.getUserProfile(userId).map(userResp => Ok(userResp))
        )

      case req @ PATCH -> Root / "users" / "me" as userId =>

        req.req.decodeAndHandle[UpdateProfileMetaRequest] { updateReq =>

          userService.updateProfileMeta(userId, updateReq).map { _ =>
            Ok()
          }
        }

      case req @ PUT -> Root / "users" / IntVar(targetId) / "roles" / roleNameStr as adminId =>
        RoleName.fromString(roleNameStr) match {
          case None => BadRequest("Unknown role")
          case Some(roleName) =>

            def process[T <: RoleUpdatePayload: Decoder]: F[Response[F]] = {
              req.req.decodeAndHandle[T] { (payload: T) =>
                userService.assignRole(adminId, UserId(targetId), roleName, payload).map(_ => NoContent())
              }
            }

            roleName match {
              case RoleName.Admin | RoleName.Curator | RoleName.Mentor |
                RoleName.Moderator | RoleName.Roop | RoleName.Teacher =>
                process[SchoolsPayload]

              case RoleName.Student =>
                process[StudentDataPayload]

              case RoleName.Default =>
                process[EmptyPayload]
            }
        }

      case DELETE -> Root / "users" / IntVar(targetId) / "roles" / roleNameStr as adminId =>
        RoleName.fromString(roleNameStr) match {
          case None =>
            BadRequest("Unknown role")

          case Some(roleName) =>
            handleAppError(
              userService.revokeRole(adminId, UserId(targetId), roleName).map(_ => NoContent())
            )
        }
    }

  def public[F[_]: Concurrent](userService: UserService[F]): HttpRoutes[F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    HttpRoutes.of {

      case GET -> Root / "users" / IntVar(targetId) =>
        handleAppError(
          userService.getUserProfile(UserId(targetId)).map(userResp => Ok(userResp))
        )
    }
