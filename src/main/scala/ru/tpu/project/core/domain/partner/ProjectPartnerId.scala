package ru.tpu.project.core.domain.partner

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.id.NanoId
import sttp.tapir.Schema

case class ProjectPartnerId(value: NanoId[16], verbose: Option[String])
object ProjectPartnerId:
  given Decoder[ProjectPartnerId] = deriveDecoder
  given Encoder[ProjectPartnerId] = deriveEncoder

  given Schema[ProjectPartnerId] = Schema.derived[ProjectPartnerId]