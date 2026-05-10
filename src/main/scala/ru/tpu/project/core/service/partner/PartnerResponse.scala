package ru.tpu.project.core.service.partner

import io.circe.generic.semiauto.deriveDecoder
import io.circe.{Decoder, Encoder}
import sttp.tapir.Schema
import ru.tpu.project.core.domain.common.strings.{Link, SafeString}
import ru.tpu.project.core.domain.partner.{ProjectPartner, ProjectPartnerId}

case class PartnerResponse(
  id: ProjectPartnerId,
  name: SafeString[0, 127],
  profilePicture: Option[Link]
)
object PartnerResponse:

  given Encoder[PartnerResponse] = Encoder.forProduct3("id", "name", "profilePicture") { p =>
    (
      p.id.asInstanceOf[String],
      p.name,
      p.profilePicture
    )
  }

  given Decoder[PartnerResponse] = deriveDecoder

  given Schema[PartnerResponse] = Schema.derived

  def fromPartner(p: ProjectPartner): PartnerResponse =
    PartnerResponse(
      id = p.projectPartnerId,
      name = p.name,
      profilePicture = p.profilePicture
    )