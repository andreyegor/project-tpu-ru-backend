package ru.tpu.project.core.domain.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*

import ru.tpu.project.core.domain.common.strings.*
import ru.tpu.project.core.domain.skill.Skill

case class UserMeta(
  firstName: LimitedString[1, 255],
  lastName: LimitedString[1, 255],
  bio: SafeString[0, 511],
  skills: List[Skill]
)

object UserMeta:
  given Encoder[UserMeta] = deriveEncoder[UserMeta]
  given Decoder[UserMeta] = deriveDecoder[UserMeta]
