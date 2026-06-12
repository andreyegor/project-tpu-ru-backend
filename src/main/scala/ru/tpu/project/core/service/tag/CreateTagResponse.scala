package ru.tpu.project.core.service.tag

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import ru.tpu.project.core.domain.project.tag.*
import sttp.tapir.Schema

case class CreateTagResponse(
  tagId: ProjectTagId
)

object CreateTagResponse:
  def fromTag(tag: ProjectTag) =
    CreateTagResponse(tag.tagId)
  given Encoder[CreateTagResponse] = deriveEncoder
  given Decoder[CreateTagResponse] = deriveDecoder
  given Schema[CreateTagResponse] = Schema.derived
