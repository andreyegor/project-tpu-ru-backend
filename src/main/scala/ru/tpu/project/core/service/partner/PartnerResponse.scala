package ru.tpu.project.core.service.partner

import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import sttp.tapir.Schema
import java.util.UUID

import ru.tpu.project.core.domain.common.strings.Link

case class PartnerResponse(
  id: UUID,
  name: String,
  profilePicture: Option[Link]
)
object PartnerResponse:
  given Encoder[PartnerResponse] = deriveEncoder
  given Decoder[PartnerResponse] = deriveDecoder

  given Schema[Link] = Schema.string

  given Schema[PartnerResponse] = Schema.derived