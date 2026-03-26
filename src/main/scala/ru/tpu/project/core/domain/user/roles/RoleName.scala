package ru.tpu.project.core.domain.user.roles

import doobie.util.meta.Meta
import io.circe.Decoder
import io.circe.Encoder

enum RoleName(val role: Role):
  case Default extends RoleName(default.Default)
  case Student extends RoleName(student.Student)
  // Наставник, Модератор, Админ, какие там мы ещё обсуждали

object RoleName:

  given Meta[RoleName] = Meta[String].imap(RoleName.valueOf)(_.toString)

  // Энкодер и декодер для маппинга в json
  given Encoder[RoleName] = Encoder.encodeString.contramap(_.toString)
  given Decoder[RoleName] = Decoder.decodeString.emap { str =>
    scala.util.Try(RoleName.valueOf(str)).toEither.left.map(_ => s"Unknown RoleName: $str")
  }
