package ru.tpu.project.http.routes

import cats.effect.Concurrent
import org.http4s._
import org.http4s.circe.CirceEntityEncoder._
import org.http4s.dsl.Http4sDsl

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.http.AppHttpHandler.decodeAndHandle
import ru.tpu.project.core.http.AppHttpHandler.handleAppError
import ru.tpu.project.core.service.user.UserService
import ru.tpu.project.http.dto.RoleUpdatePayload
import ru.tpu.project.http.dto.UpdateProfileMetaRequest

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

        req.req.decodeAndHandle[RoleUpdatePayload] { payload =>

          userService.assignRole(adminId, UserId(targetId), roleNameStr, payload).map { _ =>
            NoContent()
          }
        }

      case DELETE -> Root / "users" / IntVar(targetId) / "roles" / roleNameStr as adminId =>
        handleAppError(
          userService.revokeRole(adminId, UserId(targetId), roleNameStr).map(_ => NoContent())
        )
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
