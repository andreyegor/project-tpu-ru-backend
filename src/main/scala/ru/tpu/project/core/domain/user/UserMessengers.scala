package ru.tpu.project.core.domain.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*

import ru.tpu.project.core.domain.common.strings.LimitedString

case class UserMessengers(
  telegram: Option[LimitedString[1, 255]],
  vk: Option[LimitedString[1, 255]],
  element: Option[LimitedString[1, 255]]
)

object UserMessengers:
  given Encoder[UserMessengers] = deriveEncoder
  given Decoder[UserMessengers] = deriveDecoder
  val empty: UserMessengers = UserMessengers(None, None, None)
