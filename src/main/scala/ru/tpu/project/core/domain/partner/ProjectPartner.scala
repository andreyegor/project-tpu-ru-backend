package ru.tpu.project.core.domain.partner

import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.Link
import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectPartner(
  projectPartnerId: ProjectPartnerId,
  name: SafeString[0, 127],
  profilePicture: Option[Link]
)

object ProjectPartner:
  given Encoder[ProjectPartner] = deriveEncoder
  given Decoder[ProjectPartner] = deriveDecoder
  given Schema[ProjectPartner] = Schema.derived

