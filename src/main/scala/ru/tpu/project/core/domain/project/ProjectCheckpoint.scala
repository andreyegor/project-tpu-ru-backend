package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

case class ProjectCheckpoint(value: String) //TODO

object ProjectCheckpoint:

  def unsafe(s: String): ProjectCheckpoint =
    ProjectCheckpoint(s)

  given Encoder[ProjectCheckpoint] = deriveEncoder
  given Decoder[ProjectCheckpoint] = deriveDecoder

  given Schema[ProjectCheckpoint] = Schema.derived[ProjectCheckpoint]
