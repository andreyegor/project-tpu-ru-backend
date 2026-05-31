package ru.tpu.project.core.service.tag

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

case class CreateTagRequest(
  tagName: String
)

object CreateTagRequest:
  given Encoder[CreateTagRequest] = deriveEncoder
  given Decoder[CreateTagRequest] = deriveDecoder
  given Schema[CreateTagRequest] = Schema.derived
