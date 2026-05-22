package ru.tpu.project.http.routes.checkpoint

import ru.tpu.project.core.domain.error.ErrorPayload
import ru.tpu.project.http.openapi.OpenApiCommon.fixedStatusError
import sttp.model.StatusCode
import sttp.tapir.{EndpointOutput, oneOf, oneOfDefaultVariant, oneOfVariantValueMatcher}

object CheckpointErrors:

  private val checkpointNotFoundExample = ErrorPayload(
    "CHECKPOINT_NOT_FOUND",
    "Checkpoint not found"
  )

  private val missingCapabilityExample = ErrorPayload(
    "MISSING_CAPABILITY",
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
        missingCapabilityExample
      )) {
        case (_, payload: ErrorPayload) =>
          payload.code == "MISSING_CAPABILITY"
      },

      oneOfDefaultVariant(fixedStatusError(
        StatusCode.InternalServerError,
        "Internal server error.",
        ErrorPayload("INTERNAL_ERROR", "Internal server error")
      ))
    )
