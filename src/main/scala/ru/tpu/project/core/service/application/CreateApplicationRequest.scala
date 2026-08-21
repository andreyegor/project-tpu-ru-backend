package ru.tpu.project.core.service.application

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.role.ProjectRoleId

case class CreateApplicationRequest(
  roleId: ProjectRoleId
)

object CreateApplicationRequest:
  given Decoder[CreateApplicationRequest] = deriveDecoder
  given Encoder[CreateApplicationRequest] = deriveEncoder
  given Schema[CreateApplicationRequest] = Schema.derived
