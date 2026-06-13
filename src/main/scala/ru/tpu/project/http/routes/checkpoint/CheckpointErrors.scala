package ru.tpu.project.http.routes.checkpoint

import sttp.model.StatusCode
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.domain.error.ErrorPayload
import ru.tpu.project.http.openapi.OpenApiCommon.fixedStatusError

object CheckpointErrors:

  private val checkpointNotFoundExample = ErrorPayload(
    "CHECKPOINT_NOT_FOUND",
    "Checkpoint not found"
  )

  private val insufficientPermissionsExample = ErrorPayload(
    "INSUFFICIENT_PERMISSIONS",
    "You do not have permission to edit checkpoints"
  )

  val checkpointErrorOutput: EndpointOutput[(StatusCode, ErrorPayload)] =
    oneOf[(StatusCode, ErrorPayload)](
      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.NotFound,
        "Checkpoint not found.",
        checkpointNotFoundExample
      )) {
        case (_, payload: ErrorPayload) =>
          payload.code == "CHECKPOINT_NOT_FOUND"
      },

      oneOfVariantValueMatcher(fixedStatusError(
        StatusCode.Forbidden,
        "You do not have permission to edit checkpoints.",
        insufficientPermissionsExample
      )) {
        case (_, payload: ErrorPayload) =>
          payload.code == "INSUFFICIENT_PERMISSIONS"
      },

      oneOfDefaultVariant(statusCode.and(jsonBody[ErrorPayload]))
    )
