package ru.tpu.project.core.domain.project.tag

import io.circe.{Decoder, Encoder}
import ru.tpu.project.core.domain.common.id.NanoId
import sttp.tapir.Schema

opaque type ProjectTagId = NanoId[16]

object ProjectTagId:
  def unsafe(value: String): ProjectTagId =
    NanoId.unsafe(value)

  def random: ProjectTagId =
    NanoId.random

  def fromString(s: String): Option[ProjectTagId] =
    NanoId.fromString(s)

  extension (id: ProjectTagId) def value: String = id.asInstanceOf[String]

  given Encoder[ProjectTagId] = Encoder.encodeString.contramap(_.toString)
  given Decoder[ProjectTagId] = Decoder.decodeString.map(ProjectTagId.unsafe)
  given Schema[ProjectTagId] = Schema.string