package ru.tpu.project.core.domain.project.checkpoint

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import sttp.tapir.Schema

case class ProjectCheckpoints(
  id: ProjectCheckpointId,
  checkpoints: List[ProjectCheckpoint]
) //TODO

object ProjectCheckpoints:
  given Encoder[ProjectCheckpoints] = deriveEncoder
  given Decoder[ProjectCheckpoints] = deriveDecoder

  given Schema[ProjectCheckpoints] = Schema.derived[ProjectCheckpoints]
