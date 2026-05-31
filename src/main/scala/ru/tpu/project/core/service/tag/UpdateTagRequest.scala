package ru.tpu.project.core.service.tag

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import io.scalaland.chimney.dsl.into
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.tag.ProjectTag
import ru.tpu.project.core.domain.project.tag.ProjectTagId

// Для PUT /api/tags/{tagId}
case class UpdateTagRequest(
  tagId: ProjectTagId,
  tagName: String
):
  def toTag: ProjectTag =
    this.into[ProjectTag].transform

object UpdateTagRequest:
  given Encoder[UpdateTagRequest] = deriveEncoder
  given Decoder[UpdateTagRequest] = deriveDecoder
  given Schema[UpdateTagRequest] = Schema.derived
