package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject

import scala.util.Try
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.DecodeResult
import sttp.tapir.Schema

enum ProjectStatus(val str: String):
  case Pending extends ProjectStatus("pending")
  case Active extends ProjectStatus("active")
  case Completed extends ProjectStatus("completed")
  case Archived extends ProjectStatus("archived")
  case Rejected extends ProjectStatus("rejected")
  case Approved extends ProjectStatus("approved")
  case NeedsRework extends ProjectStatus("needsrework")

  def canTransitionTo(newStatus: ProjectStatus, userRole: Role): Boolean =
    (this, newStatus, userRole.typeMeta) match
      // Ментор (владелец проекта) отправляет на повторную проверку
      case (ProjectStatus.NeedsRework, ProjectStatus.Pending, RoleObject.Mentor) => true
      // Модератор и Админ выносят вердикт
      case (ProjectStatus.Pending, ProjectStatus.Approved | ProjectStatus.NeedsRework | ProjectStatus.Rejected, RoleObject.Moderator | RoleObject.Admin) => true
      // Любой другой переход запрещен
      case _ => false

  def canTransitionTo(newStatus: ProjectStatus, roleObject: RoleObject): Boolean =
    (this, newStatus, roleObject) match
      case (ProjectStatus.NeedsRework, ProjectStatus.Pending, RoleObject.Mentor) => true
      case (ProjectStatus.Pending, ProjectStatus.Approved | ProjectStatus.NeedsRework | ProjectStatus.Rejected, RoleObject.Moderator | RoleObject.Admin) => true
      case _ => false

  def canTransitionTo(newStatus: ProjectStatus, roles: Set[Role]): Boolean =
    roles.exists(r => canTransitionTo(newStatus, r))

object ProjectStatus:

  def fromString(s: String): Option[ProjectStatus] =
    ProjectStatus.values.find(_.str == s.toLowerCase)

  def canTransitionTo(currentStatus: ProjectStatus, newStatus: ProjectStatus, userRole: Role): Boolean =
    currentStatus.canTransitionTo(newStatus, userRole)

  given Encoder[ProjectStatus] = Encoder.encodeString.contramap(_.str)

  given Decoder[ProjectStatus] = Decoder.decodeString.emap { str =>
    fromString(str).toRight(s"Invalid ProjectStatus: $str")
  }

  given Schema[ProjectStatus] = Schema.derivedEnumeration()

  given Codec[String, ProjectStatus, CodecFormat.TextPlain] =
    Codec.string.mapDecode(s =>
      Try(ProjectStatus.valueOf(s)).toEither match
        case Right(v) => DecodeResult.Value(v)
        case Left(_) => DecodeResult.Mismatch(s, s"Invalid ProjectStatus: $s")
    )(_.toString)
