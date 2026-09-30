package ru.tpu.project.http.routes.notification

import cats.effect.Async
import cats.syntax.all.*
import org.http4s.HttpRoutes
import sttp.model.StatusCode
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.notification.NotificationId
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.notification.NotificationCreateRequest
import ru.tpu.project.core.service.notification.NotificationFindResponse
import ru.tpu.project.core.service.notification.NotificationService
import ru.tpu.project.http.common.TapirCommon.serverInterpreter
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.openapi.OpenApiCommon.appErrorToTapir
import ru.tpu.project.http.routes.notification.NotificationErrors.notificationErrorOutput

object NotificationRoutes:
  private val accessCookieInput = cookie[Option[SessionAccessToken]]("accessToken")

  // GET /api/notifications
  private val findNewestEndpoint = endpoint.get
    .in("notifications")
    .in(query[Int]("offset").default(0).validate(Validator.min(0)))
    .in(query[Int]("limit").default(20).validate(Validator.inRange(1, 50)))
    .out(jsonBody[NotificationFindResponse].description("Лента уведомлений (новые первыми)"))
    .errorOut(notificationErrorOutput)

  // POST /api/notifications/view
  private val viewNotificationsEndpoint = endpoint.post
    .in("notifications" / "view")
    .in(jsonBody[List[NotificationId]].description("ID уведомлений для отметки просмотренными"))
    .out(statusCode(StatusCode.NoContent).description("Уведомления отмечены просмотренными"))
    .errorOut(notificationErrorOutput)

  // DELETE /api/notifications/{notificationId}
  private val deleteNotificationEndpoint = endpoint.delete
    .in("notifications" / path[NotificationId]("notificationId"))
    .out(statusCode(StatusCode.NoContent).description("Уведомление удалено"))
    .errorOut(notificationErrorOutput)

  // POST /api/notifications — внешний способ создания уведомлений (только для админов)
  private val createNotificationEndpoint = endpoint.post
    .in("notifications")
    .in(jsonBody[NotificationCreateRequest].description("Данные уведомления: получатели, текст, тихий режим"))
    .out(statusCode(StatusCode.NoContent).description("Уведомления успешно созданы"))
    .errorOut(notificationErrorOutput)

  def authedEndpoints: List[AnyEndpoint] =
    List(
      findNewestEndpoint,
      viewNotificationsEndpoint,
      deleteNotificationEndpoint,
      createNotificationEndpoint
    ).map(_.tag("notification"))

  def routes[F[_]: Async](
    notificationService: NotificationService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val findNewestServer = findNewestEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (callerId: UserId) => (offset, limit) =>
        notificationService
          .findNewest(callerId, offset, limit)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val viewServer = viewNotificationsEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (callerId: UserId) => (ids: List[NotificationId]) =>
        notificationService
          .view(callerId, ids.toSet)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val deleteServer = deleteNotificationEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (callerId: UserId) => (notificationId: NotificationId) =>
        notificationService
          .delete(callerId, notificationId)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val createServer = createNotificationEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (callerId: UserId) => (req: NotificationCreateRequest) =>
        notificationService
          .create(callerId, req)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(
      List(findNewestServer, viewServer, deleteServer, createServer)
    )