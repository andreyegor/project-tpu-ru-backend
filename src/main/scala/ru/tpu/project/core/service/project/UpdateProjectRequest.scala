package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.derivation.ConfiguredDecoder
import io.circe.derivation.ConfiguredEncoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema
import sttp.tapir.generic.auto.*

import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.tag.ProjectTagId

given Configuration = Configuration.default.withDiscriminator("type")

sealed trait UpdateProjectRequest derives ConfiguredDecoder, ConfiguredEncoder:
  def title: String
  def description: String
  def roles: List[RoleUpdateDto]
  def tagIds: Set[ProjectTagId]

object UpdateProjectRequest:
  given Configuration = Configuration.default.withDiscriminator("type")

  case class Study(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    problem: String,
    goal: String,
    mvp: List[String],
  ) extends UpdateProjectRequest

  case class Case(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    problem: String,
    context: String,
    audience: String,
    requirements: List[String],
    mvp: List[String]
  ) extends UpdateProjectRequest

  case class Real(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    productVision: String,
    projectGoal: String,
    businessGoal: String,
    audience: String,
    requirements: List[String],
    metrics: List[String]
  ) extends UpdateProjectRequest

  given Schema[UpdateProjectRequest] = Schema.derived[UpdateProjectRequest]

case class RoleUpdateDto(
  roleId: Option[ProjectRoleId],
  placesCount: Int,
  minPlacesCount: Int,
  metaName: String,
  metaDescription: String
)

object RoleUpdateDto:
  given Decoder[RoleUpdateDto] = deriveDecoder[RoleUpdateDto]
  given Encoder[RoleUpdateDto] = deriveEncoder[RoleUpdateDto]
  given Schema[RoleUpdateDto] = Schema.derived[RoleUpdateDto]