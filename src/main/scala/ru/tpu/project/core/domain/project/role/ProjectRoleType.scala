package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.common.strings.SafeString

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import sttp.tapir.Schema

case class ProjectRoleType(
  id: ProjectRoleTypeId,
  name: SafeString[2, 64]
)

object ProjectRoleType:
  given Encoder[ProjectRoleType] = deriveEncoder
  given Decoder[ProjectRoleType] = deriveDecoder
  given Schema[ProjectRoleType] = Schema.derived

