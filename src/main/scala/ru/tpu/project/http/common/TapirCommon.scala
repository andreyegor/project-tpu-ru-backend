package ru.tpu.project.http.common

import cats.effect.Async
import io.circe.generic.auto._
import sttp.tapir.DecodeResult
import sttp.model.StatusCode
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._
import sttp.tapir.server.http4s.Http4sServerInterpreter
import sttp.tapir.server.http4s.Http4sServerOptions
import sttp.tapir.server.interceptor.decodefailure.DecodeFailureHandler
import sttp.tapir.server.interceptor.decodefailure.DefaultDecodeFailureHandler
import sttp.tapir.server.model.ValuedEndpointOutput

import ru.tpu.project.core.domain.error
import ru.tpu.project.core.domain.error.ErrorPayload

object TapirCommon:
  private val invalidRequestCode = "INVALID_REQUEST"

  private def decodeAppErrorMessage(message: String): Option[ErrorPayload] =
    error.AppError
      .decode(message)
      .map((code, msg) => ErrorPayload(code, msg))

  private def decodeJsonExceptionAppError(
    jsonDecodeException: DecodeResult.Error.JsonDecodeException
  ): Option[ErrorPayload] =
    jsonDecodeException.errors.collectFirst(Function.unlift(error => decodeAppErrorMessage(error.msg)))

  @annotation.tailrec
  private def unwrapAppError(throwable: Throwable): Option[error.AppError] =
    throwable match
      case null => None
      case appError: error.AppError => Some(appError)
      case other => unwrapAppError(other.getCause)

  private def decodeFailurePayload(
    decodeFailure: DecodeResult.Failure,
    fallbackMessage: String
  ): ErrorPayload =
    decodeFailure match
      case DecodeResult.Error(_, jsonDecodeException: DecodeResult.Error.JsonDecodeException) =>
        decodeJsonExceptionAppError(jsonDecodeException)
          .orElse(unwrapAppError(jsonDecodeException).map(appError => ErrorPayload(appError.code, appError.msg)))
          .getOrElse(ErrorPayload(invalidRequestCode, fallbackMessage))
      case DecodeResult.Error(_, throwable) =>
        unwrapAppError(throwable)
          .map(appError => ErrorPayload(appError.code, appError.msg))
          .getOrElse(ErrorPayload(invalidRequestCode, fallbackMessage))
      case _ => ErrorPayload(invalidRequestCode, fallbackMessage)

  def serverInterpreter[F[_]: Async]: Http4sServerInterpreter[F] =
    val defaultDecodeFailureHandler = DefaultDecodeFailureHandler[F]

    val decodeFailureHandler = DecodeFailureHandler.pure[F] { ctx =>
      defaultDecodeFailureHandler.respond(ctx).map { case (status, responseHeaders) =>
        val message = defaultDecodeFailureHandler.failureMessage(ctx)
        val payload = decodeFailurePayload(ctx.failure, message)

        ValuedEndpointOutput(
          statusCode.and(headers).and(jsonBody[ErrorPayload]),
          (status, responseHeaders, payload)
        )
      }
    }

    Http4sServerInterpreter[F](
      Http4sServerOptions
        .customiseInterceptors[F]
        .decodeFailureHandler(decodeFailureHandler)
        .options
    )

  def fixedStatusError(
    status: StatusCode,
    description: String,
    example: ErrorPayload
  ): EndpointOutput[(StatusCode, ErrorPayload)] =
    statusCode(status)
      .and(
        jsonBody[ErrorPayload]
          .description(description)
          .example(example)
      )
      .map[(StatusCode, ErrorPayload)](payload => (status, payload))(_._2)

  def appErrorToTapir(err: error.AppError): (StatusCode, ErrorPayload) =
    val payload = ErrorPayload(err.code, err.msg)

    err match
      case _: error.RepositoryError.NotFound => (StatusCode.UnprocessableEntity, payload)
      case _: error.RepositoryError.Conflict => (StatusCode.Conflict, payload)
      case _: error.UserError.Conflict => (StatusCode.Conflict, payload)
      case _: error.ValidationError => (StatusCode.BadRequest, payload)
      case _: error.SecurityError.NotValid => (StatusCode.Forbidden, payload)
      case _: error.AccessError.Forbidden => (StatusCode.Forbidden, payload)
      case _: error.AccessError.AuthorizationFailed => (StatusCode.Forbidden, payload)
      case _: error.ClientError.Timeout => (StatusCode.GatewayTimeout, payload)
      case _: error.ClientError => (StatusCode.BadGateway, payload)
