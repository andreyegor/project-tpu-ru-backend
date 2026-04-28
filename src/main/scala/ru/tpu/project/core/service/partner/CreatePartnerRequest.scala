package ru.tpu.project.core.service.partner

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.strings.LimitedString
import sttp.tapir.Schema

case class CreatePartnerRequest(
  name: String,
  profilePicture: Option[LimitedString[0,255]]
)

object CreatePartnerRequest:
  given Encoder[CreatePartnerRequest] = deriveEncoder
  given Decoder[CreatePartnerRequest] = deriveDecoder
  given Schema[CreatePartnerRequest] = Schema.derived
