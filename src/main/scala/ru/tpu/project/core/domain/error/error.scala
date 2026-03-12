package ru.tpu.project.core.domain.error

import cats.effect.Concurrent
import org.http4s.Response
import org.http4s.dsl.Http4sDsl

sealed trait AppError extends Throwable with Product with Serializable:
  val code: String = ""
  val msg: String = ""

  def toResponse[F[_]: Concurrent]: F[Response[F]] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    this match {
      case _: RepositoryError.NotFound        => UnprocessableEntity(msg)
      case _: RepositoryError.Conflict        => Conflict(msg)
      case _: UserError.Conflict              => Conflict(msg)
      case _: ValidationError                 => BadRequest(msg)
      case _: SecurityError.NotValid          => Forbidden(msg)
      case _: AccessError.Forbidden           => Forbidden(msg)
      case _: AccessError.AuthorizationFailed => Forbidden(msg)
      case _: ClientError.Timeout             => GatewayTimeout(msg)
      case _: ClientError                     => BadGateway(msg)
    }

sealed trait RepositoryError extends AppError
object RepositoryError:
  final case class NotFound(
      override val code: String = "",
      override val msg: String = ""
  ) extends RepositoryError
  final case class Conflict(
      override val code: String = "",
      override val msg: String = ""
  ) extends RepositoryError

sealed trait UserError extends AppError
object UserError:
  final case class Conflict(
      override val code: String = "",
      override val msg: String = ""
  ) extends UserError

sealed trait ClientError extends AppError
object ClientError:
  final case class AuthFailed(
      override val code: String = "",
      override val msg: String = ""
  ) extends ClientError
  final case class BadRequest(
      override val code: String = "",
      override val msg: String = ""
  ) extends ClientError
  final case class UnexpectedStatus(
      override val code: String = "",
      override val msg: String = ""
  ) extends ClientError
  final case class InvalidJson(
      override val code: String = "",
      override val msg: String = ""
  ) extends ClientError
  final case class Timeout(
      override val code: String = "",
      override val msg: String = ""
  ) extends ClientError

sealed trait ValidationError extends AppError
object ValidationError:
  final case class TooLong(
      override val code: String = "",
      override val msg: String = ""
  ) extends ValidationError
  final case class Invalid(
      override val code: String = "",
      override val msg: String = ""
  ) extends ValidationError

sealed trait SecurityError extends AppError
object SecurityError:
  final case class NotValid(
      override val code: String = "",
      override val msg: String = ""
  ) extends SecurityError

sealed trait AccessError extends AppError
object AccessError:
  final case class Forbidden(
      override val code: String = "",
      override val msg: String = ""
  ) extends AccessError
  final case class AuthorizationFailed(
      override val code: String = "",
      override val msg: String = ""
  ) extends AccessError
