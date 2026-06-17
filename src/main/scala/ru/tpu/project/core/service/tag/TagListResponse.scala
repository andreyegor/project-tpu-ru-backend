package ru.tpu.project.core.service.tag

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.project.tag.ProjectTag
import sttp.tapir.Schema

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