package ru.tpu.project.core.domain.project.tag

import io.circe.{Decoder, Encoder}
import ru.tpu.project.core.domain.common.id.NanoId
import sttp.tapir.Schema

opaque type ProjectTagId = NanoId[16]

object ProjectTagId:
  def apply(value: String) =
    NanoId.fromString(value)
  def unsafe(value: String) =
    NanoId[16].unsafe(value)
  def random: ProjectTagId =
    NanoId[16].random

  given Encoder[ProjectTagId] = Encoder.encodeString.contramap(_.toString)
  given Decoder[ProjectTagId] = Decoder.decodeString.map(ProjectTagId.unsafe)
  given Schema[ProjectTagId] = Schema.string

