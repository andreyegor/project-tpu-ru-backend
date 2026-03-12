package ru.tpu.project.core.domain.user.roles.student

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._
import ru.tpu.project.core.domain.common.strings._

case class StudentMeta(
    group: LimitedString[0, 63]
)

object StudentMeta:
  given Encoder[StudentMeta] = deriveEncoder[StudentMeta]
  given Decoder[StudentMeta] = deriveDecoder[StudentMeta]
