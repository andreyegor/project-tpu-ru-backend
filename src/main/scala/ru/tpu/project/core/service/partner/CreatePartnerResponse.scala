package ru.tpu.project.core.service.partner

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.id.NanoId

case class CreatePartnerResponse(id: NanoId[16])

object CreatePartnerResponse:
  import ru.tpu.project.core.domain.common.id.NanoId

  private given Encoder[NanoId[16]] = Encoder.encodeString.contramap(_.asInstanceOf[String])

  given Encoder[CreatePartnerResponse] = deriveEncoder
  given Schema[CreatePartnerResponse] = Schema.derived
