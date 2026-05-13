package ru.tpu.project.core.service.partner

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.strings.{Link, SafeString}
import sttp.tapir.Schema

case class CreatePartnerRequest(
  name: SafeString[0, 127],
  profilePicture: Option[Link]
)

object CreatePartnerRequest:
  given Encoder[CreatePartnerRequest] = deriveEncoder
  given Decoder[CreatePartnerRequest] = deriveDecoder
  given Schema[CreatePartnerRequest] = Schema.derived
