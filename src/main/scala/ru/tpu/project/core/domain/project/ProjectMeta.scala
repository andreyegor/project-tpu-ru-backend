package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectMeta(
  title: SafeString[1, 64],
  description: SafeString[1, 512],
)
object ProjectMeta:
  given Decoder[ProjectMeta] = deriveDecoder
  given Encoder[ProjectMeta] = deriveEncoder

  given Schema[ProjectMeta] = Schema.derived[ProjectMeta]
