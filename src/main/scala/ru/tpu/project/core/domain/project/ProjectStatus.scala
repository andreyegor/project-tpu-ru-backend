package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import scala.util.Try
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.DecodeResult
import sttp.tapir.Schema

import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator

enum ProjectStatus(val str: String):
  case Pending extends ProjectStatus("pending")
  case NeedsRework extends ProjectStatus("needsrework")
  case Recruiting extends ProjectStatus("recruiting")
  case RecruitmentCompleted extends ProjectStatus("recruitmentcompleted")
  case InProgress extends ProjectStatus("inprogress")
  case Completed extends ProjectStatus("completed")
  case NotImplemented extends ProjectStatus("notimplemented")
  case Rejected extends ProjectStatus("rejected")

  def canTransitionTo(newStatus: ProjectStatus, userRole: Role): Boolean =
    canTransitionTo(newStatus, userRole.typeMeta)

  def canTransitionTo(newStatus: ProjectStatus, roleObject: RoleObject): Boolean =
    (this, newStatus, roleObject) match
      // Ментор отправляет на повторную проверку
      case (ProjectStatus.NeedsRework, ProjectStatus.Pending, Mentor) => true
      // Модератор и Админ выносят вердикт по заявке
      case (ProjectStatus.Pending, ProjectStatus.Recruiting | ProjectStatus.NeedsRework | ProjectStatus.Rejected, Moderator | Admin) => true
      // Админ отмечает проект нереализованным
      case (_, ProjectStatus.NotImplemented, Admin) => true
      // Любой другой переход запрещен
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
