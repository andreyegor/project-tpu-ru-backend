package ru.tpu.project.http.routes

import cats.effect.Concurrent
import org.http4s._
import org.http4s.circe.CirceEntityEncoder._
import org.http4s.dsl.Http4sDsl

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.http.AppHttpHandler.handleAppError
import ru.tpu.project.core.service.user.UserService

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

    }

  def public[F[_] : Concurrent](userService: UserService[F]): HttpRoutes[F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    HttpRoutes.of {

      case GET -> Root / "users" / IntVar(targetId) =>
        handleAppError(
          userService.getUserProfile(UserId(targetId)).map(userResp => Ok(userResp))
        )
      }
