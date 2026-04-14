package ru.tpu.project.http.routes

import cats.data.EitherT
import cats.effect.Concurrent
import io.circe.Decoder
import org.http4s._
import org.http4s.circe.CirceEntityEncoder._
import org.http4s.dsl.Http4sDsl
import scala.util.Try

import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.default.Default
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.domain.user.roles.roop.Roop
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.teacher.Teacher
import ru.tpu.project.core.domain.user.roles.usecase.http.RoleResponceUpdate
import ru.tpu.project.core.domain.user.roles.usecase.http.RoleResponceUpdate._
import ru.tpu.project.core.domain.user.usecase.http._
import ru.tpu.project.core.http.AppHttpHandler.decodeAndHandle
import ru.tpu.project.core.http.AppHttpHandler.handleAppError
import ru.tpu.project.core.service.user.UserService

object UserRoutes:
  def authed[F[_]: Concurrent](userService: UserService[F]): AuthedRoutes[UserId, F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    type RolePayloadHandler = Request[F] => F[Response[F]]

    def process[T <: RoleResponceUpdate: Decoder](
      req: Request[F],
      adminId: UserId,
      targetId: UserId
    ): F[Response[F]] =
      req.decodeAndHandle[T] { payload =>
        userService.assignRole(adminId, payload.toRole(targetId)).map(_ => NoContent())
      }(
        EitherT.leftT[F, F[Response[F]]](ValidationError.Invalid("INVALID_REQ", "Empty request body"))
      )

    def handlersByRole(adminId: UserId, targetId: UserId): Map[RoleObject, RolePayloadHandler] =
      Map(
        Admin -> (req => process[AdminUseCase](req, adminId, targetId)),
        Curator -> (req => process[CuratorUseCase](req, adminId, targetId)),
        Default -> (req => process[DefaultUseCase](req, adminId, targetId)),
        Mentor -> (req => process[MentorUseCase](req, adminId, targetId)),
        Moderator -> (req => process[ModeratorUseCase](req, adminId, targetId)),
        Roop -> (req => process[RoopUseCase](req, adminId, targetId)),
        Student -> (req => process[StudentUseCase](req, adminId, targetId)),
        Teacher -> (req => process[TeacherUseCase](req, adminId, targetId))
      )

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
        }(
          EitherT.leftT[F, F[Response[F]]](ValidationError.Invalid("INVALID_REQUEST", "Empty request body")
          )
        )

      case req @ PUT -> Root / "users" / IntVar(targetId) / "roles" / roleNameStr as adminId =>
        Role.fromName(roleNameStr) match {
          case None =>
            ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role").toResponse

          case Some(role) =>
            handlersByRole(adminId, UserId(targetId)).get(role) match {
              case Some(handler) => handler(req.req)
              case None => ValidationError.Invalid("UNSUPPORTED_ROLE", "Unsupported role").toResponse
            }
        }

      case DELETE -> Root / "users" / IntVar(targetId) / "roles" / roleNameStr as adminId =>
        Role.fromName(roleNameStr) match {
          case None => ValidationError.Invalid("UNKNOWN_ROLE", "Unknown role").toResponse
          case Some(role) =>
            handleAppError(userService.revokeRole(adminId, UserId(targetId), role).map(_ => NoContent()))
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
