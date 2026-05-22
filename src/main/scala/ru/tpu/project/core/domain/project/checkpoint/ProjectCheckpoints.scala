package ru.tpu.project.core.domain.project.checkpoint

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.strings.SafeString
import sttp.tapir.Schema

case class ProjectCheckpoints(
  id: ProjectCheckpointId,
  name: SafeString[0, 255],
  checkpoints: List[ProjectCheckpoint]
)

object ProjectCheckpoints:
  given Encoder[ProjectCheckpoints] = deriveEncoder
  given Decoder[ProjectCheckpoints] = deriveDecoder

  given Schema[ProjectCheckpoints] = Schema.derived[ProjectCheckpoints]
