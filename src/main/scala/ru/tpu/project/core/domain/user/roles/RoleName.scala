package ru.tpu.project.core.domain.user.roles

import doobie.util.meta.Meta
import io.circe.Decoder
import io.circe.Encoder

enum RoleName:
  case Default
  case Student
  // Наставник, Модератор, Админ, какие там мы ещё обсуждали

  def capabilities: Set[UserCapability] = this match
    case RoleName.Default => Set(
        UserCapability.CanUpdateEmailByApi,
        UserCapability.CanUpdateFullNameByApi,
        UserCapability.CanUpdateProfileDescription
      )
    case RoleName.Student => Set(
        UserCapability.CanReadStudentData,
        UserCapability.CanApplyOnProjectRoles
      )

object RoleName:

  given Meta[RoleName] = Meta[String].imap(RoleName.valueOf)(_.toString)

  // Энкодер и декодер для маппинга в json
  given Encoder[RoleName] = Encoder.encodeString.contramap(_.toString)
  given Decoder[RoleName] = Decoder.decodeString.emap { str =>
    scala.util.Try(RoleName.valueOf(str)).toEither.left.map(_ => s"Unknown RoleName: $str")
  }
