package ru.tpu.project.core.domain.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._
import ru.tpu.project.core.domain.common.strings._

case class UserMeta(
    firstName: LimitedString[1, 255],
    lastName: LimitedString[1, 255],
    bio: SafeString[0, 511],
    skills: SafeString[0, 255],
    experience: SafeString[0, 255]
)

object UserMeta:
  given Encoder[UserMeta] = deriveEncoder[UserMeta]
  given Decoder[UserMeta] = deriveDecoder[UserMeta]
