package ru.tpu.project.core.service.tag

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.tag.ProjectTag

case class TagListResponse(
  tags: List[ProjectTag],
  total: Long,
  offset: Int,
  limit: Int
)

object TagListResponse:
  given Encoder[TagListResponse] = deriveEncoder
  given Decoder[TagListResponse] = deriveDecoder
  given Schema[TagListResponse] = Schema.derived[TagListResponse]
