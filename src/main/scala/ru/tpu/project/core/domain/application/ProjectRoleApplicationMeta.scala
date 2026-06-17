package ru.tpu.project.core.domain.project.role.application

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectRoleApplicationMeta(
  description: SafeString[4, 256]
)

object ProjectRoleApplicationMeta:
  given Encoder[ProjectRoleApplicationMeta] = deriveEncoder
  given Decoder[ProjectRoleApplicationMeta] = deriveDecoder
  given Schema[ProjectRoleApplicationMeta] = Schema.derived
