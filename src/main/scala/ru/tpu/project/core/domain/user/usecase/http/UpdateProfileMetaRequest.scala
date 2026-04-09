package ru.tpu.project.core.domain.user.usecase.http

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder

import ru.tpu.project.core.domain.common.strings.SafeString

case class UpdateProfileMetaRequest(
  bio: Option[SafeString[0, 512]] = None,
  skills: Option[SafeString[0, 256]] = None,
  experience: Option[SafeString[0, 256]] = None
)
object UpdateProfileMetaRequest:
  given Decoder[UpdateProfileMetaRequest] = deriveDecoder
