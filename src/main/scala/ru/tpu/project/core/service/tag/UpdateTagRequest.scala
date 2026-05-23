package ru.tpu.project.core.service.tag

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.scalaland.chimney.dsl.into
import ru.tpu.project.core.domain.project.tag.{ProjectTag, ProjectTagId}
import sttp.tapir.Schema


// Для PUT /api/tags/{tagId}
case class UpdateTagRequest(
  tagId: Option[ProjectTagId] = None,
  tagName: String
) {
  def toTag: ProjectTag =
    this.into[ProjectTag].transform
}

object UpdateTagRequest:
  given Encoder[UpdateTagRequest] = deriveEncoder
  given Decoder[UpdateTagRequest] = deriveDecoder
  given Schema[UpdateTagRequest] = Schema.derived