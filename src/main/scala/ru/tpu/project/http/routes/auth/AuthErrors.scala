package ru.tpu.project.http.routes.auth

import io.circe.generic.auto._
import sttp.model.StatusCode
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._

import ru.tpu.project.core.domain.error.ErrorPayload
import ru.tpu.project.http.openapi.OpenApiCommon._

object AuthErrors:
  private val authorizationFailedExample = ErrorPayload(
    "AUTHORIZATION_FAILED",
    "Access token cookie is missing or invalid. Authorization failed"
  )

  private val sessionNotFoundExample = ErrorPayload(
    "SESSION_NOT_FOUND",
    "Session not found or expired"
  )

  private val upstreamErrorExample = ErrorPayload(
    "UPSTREAM_ERROR",
    "External auth provider error"
  )

  private val upstreamTimeoutExample = ErrorPayload(
    "UPSTREAM_TIMEOUT",
    "External auth provider timeout"
  )

  private val invalidCookieExample = ErrorPayload(
    "INVALID_COOKIE",
    "Refresh token cookie missing or invalid"
  )

  private val invalidReqExample = ErrorPayload(
    "INVALID_REQ",
    "Invalid request"
  )

  val loginErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.BadRequest,
        "Ошибка валидации запроса. Убедись, что все обязательные поля (code, codeVerifier) ​​заполнены и не пусты.",
        invalidReqExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.BadRequest
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.BadGateway,
        "API ТПУ вернул ошибку или недействительный ответ.",
        upstreamErrorExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.BadGateway
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.GatewayTimeout,
        "Запрос к API ТПУ истек по времени. Вероятно он сейчас лежит)",
        upstreamTimeoutExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.GatewayTimeout
        case _ => false
      },
      oneOfDefaultVariant(
        statusCode.and(jsonBody[ErrorPayload])
      ),
    )

  val refreshErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.Forbidden,
        "Рефреш токен отсутствует или невалиден. Нужно залогиниться.",
        invalidCookieExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.Forbidden
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.UnprocessableEntity,
        "Сессия не найдена или истекла. Нужно залогиниться.",
        sessionNotFoundExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.UnprocessableEntity
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.BadGateway,
        "API ТПУ вернул ошибку или недействительный ответ.",
        upstreamErrorExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.BadGateway
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.GatewayTimeout,
        "Запрос к API ТПУ истек по времени. Вероятно он сейчас лежит)",
        upstreamTimeoutExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.GatewayTimeout
        case _ => false
      },
      oneOfDefaultVariant(
        statusCode.and(jsonBody[ErrorPayload])
      ),
    )
  val logoutErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.Forbidden,
        "Отсутствует или недействителен рефреш токен. Запрос на выход отклонен. (что? да!)",
        invalidCookieExample
      )) {
        case (status: StatusCode, _) => status == StatusCode.Forbidden
        case _ => false
      },
      oneOfDefaultVariant(
        statusCode.and(jsonBody[ErrorPayload])
      ),
    )

  val statusErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.Unauthorized,
        "Отсутствует или недействителен access token. Требуется авторизация.",
        authorizationFailedExample
      )) {
        case (_, payload: ErrorPayload) => payload.code == "AUTHORIZATION_FAILED"
        case _ => false
      },
      oneOfDefaultVariant(
        statusCode.and(jsonBody[ErrorPayload])
      ),
    )
