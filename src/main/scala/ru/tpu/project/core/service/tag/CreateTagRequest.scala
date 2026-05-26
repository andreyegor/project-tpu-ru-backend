package ru.tpu.project.core.service.tag

import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import sttp.tapir.Schema

case class CreateTagRequest(
  tagName: String
)

object CreateTagRequest:
  given Encoder[CreateTagRequest] = deriveEncoder
  given Decoder[CreateTagRequest] = deriveDecoder
  given Schema[CreateTagRequest] = Schema.derived
