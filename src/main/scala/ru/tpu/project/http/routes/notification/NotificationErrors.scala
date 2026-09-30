package ru.tpu.project.http.routes.notification

import sttp.model.StatusCode
import sttp.tapir.EndpointOutput
import sttp.tapir.json.circe.jsonBody
import sttp.tapir.oneOf
import sttp.tapir.oneOfDefaultVariant
import sttp.tapir.oneOfVariantValueMatcher
import sttp.tapir.statusCode

import ru.tpu.project.core.domain.error.ErrorPayload
import ru.tpu.project.http.openapi.OpenApiCommon.fixedStatusError

object NotificationErrors:

  val notificationErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.Forbidden,
        "Недостаточно прав.",
        ErrorPayload("INSUFFICIENT_PERMISSIONS", "You do not have permission to do this.")
      )) {
        case (_, p: ErrorPayload) => p.code == "INSUFFICIENT_PERMISSIONS"
        case _ => false
      },
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.UnprocessableEntity,
        "Уведомление не найдено.",
        ErrorPayload("NOTIFICATION_NOT_FOUND", "Notification not found")
      )) {
        case (_, p: ErrorPayload) => p.code == "NOTIFICATION_NOT_FOUND"
        case _ => false
      },
      oneOfDefaultVariant(statusCode.and(jsonBody[ErrorPayload]))
    )
