package ru.tpu.project.core.domain.partner

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.id.NanoId
import sttp.tapir.Schema

case class ProjectPartnerId(value: NanoId[16], verbose: Option[String])
object ProjectPartnerId:

  import ru.tpu.project.core.domain.common.id.NanoId

  private given Encoder[NanoId[16]] = Encoder.encodeString.contramap(_.asInstanceOf[String])

  private given Decoder[NanoId[16]] = Decoder.decodeString.map(NanoId.unsafe[16])

  given Decoder[ProjectPartnerId] = deriveDecoder

  given Encoder[ProjectPartnerId] = deriveEncoder

  given Schema[ProjectPartnerId] = Schema.derived
