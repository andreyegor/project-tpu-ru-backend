package ru.tpu.project.core.domain.partner

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import sttp.tapir.Schema

import java.util.UUID

case class ProjectPartnerId(
  value: UUID,
  verbose: Option[String]
)
object ProjectPartnerId:
  given Decoder[ProjectPartnerId] = deriveDecoder
  given Encoder[ProjectPartnerId] = deriveEncoder

  given Schema[ProjectPartnerId] = Schema.derived[ProjectPartnerId]