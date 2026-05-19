package ru.tpu.project.core.domain.project.role

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectRoleMeta(
  name: SafeString[4, 64],
  description: SafeString[4, 512]
)
object ProjectRoleMeta:
  private given Schema[SafeString[4, 64]] = Schema.string

  given Decoder[ProjectRoleMeta] = deriveDecoder
  given Encoder[ProjectRoleMeta] = deriveEncoder
  given Schema[ProjectRoleMeta] = Schema.derived
