package ru.tpu.project.core.service.projectRoleType

import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import sttp.tapir.Schema

case class CreateProjectRoleTypeRequest(name: String)

object CreateProjectRoleTypeRequest:
  given Encoder[CreateProjectRoleTypeRequest] = deriveEncoder
  given Decoder[CreateProjectRoleTypeRequest] = deriveDecoder
  given Schema[CreateProjectRoleTypeRequest] = Schema.derived

case class UpdateProjectRoleTypeRequest(id: ProjectRoleTypeId, name: String)

object UpdateProjectRoleTypeRequest:
  given Encoder[UpdateProjectRoleTypeRequest] = deriveEncoder
  given Decoder[UpdateProjectRoleTypeRequest] = deriveDecoder
  given Schema[UpdateProjectRoleTypeRequest] = Schema.derived