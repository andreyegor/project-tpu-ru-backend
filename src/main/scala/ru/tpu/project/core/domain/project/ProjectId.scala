package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder

import ru.tpu.project.core.domain.common.id.NanoId

opaque type ProjectId = NanoId[8]

object ProjectId:

  def unsafe(s: String): ProjectId =
    NanoId.unsafe(s)

  def fromString(s: String): Option[ProjectId] =
    NanoId.fromString(s)

  def random: ProjectId =
    NanoId.random

  extension (id: ProjectId) def value: String = id.asInstanceOf[String]

  given Decoder[ProjectId] =
    Decoder.decodeString.map(ProjectId.unsafe)
  given Encoder[ProjectId] =
    Encoder.encodeString.contramap(_.value)
