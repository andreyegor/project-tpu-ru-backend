package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId
import ru.tpu.project.core.domain.project.tag.ProjectTagId

sealed trait UpdateProjectRequest:
  def title: String
  def description: String
  def roles: List[RoleUpdateDto]
  def tagIds: Set[ProjectTagId]

object UpdateProjectRequest:
  given given_Configuration: Configuration = Configuration.default.withDiscriminator("type")

  case class Study(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    prerequisites: String,
    projectGoal: String,
    keyFunctionality: List[String]
  ) extends UpdateProjectRequest

  case class Case(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    prerequisites: String,
    audience: List[AudienceSegmentUpdate],
    projectGoal: String,
    functional: List[String],
    problemStatement: String
  ) extends UpdateProjectRequest

  case class Real(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    productVision: String,
    audience: List[AudienceSegmentUpdate],
    projectGoal: String,
    businessGoal: String,
    functional: List[String],
    nonFunctional: List[String],
    businessMetrics: List[String],
    projectPlan: List[String]
  ) extends UpdateProjectRequest

  import io.circe.derivation.{ConfiguredDecoder, ConfiguredEncoder}

  given Decoder[UpdateProjectRequest] = ConfiguredDecoder.derived[UpdateProjectRequest]

  given Encoder[UpdateProjectRequest] = ConfiguredEncoder.derived[UpdateProjectRequest]

  given Schema[UpdateProjectRequest] = Schema.derived[UpdateProjectRequest]

case class AudienceSegmentUpdate(
  title: String,
  minAge: Option[Int],
  maxAge: Option[Int],
  description: String
)

object AudienceSegmentUpdate:
  given Decoder[AudienceSegmentUpdate] = deriveDecoder
  given Encoder[AudienceSegmentUpdate] = deriveEncoder
  given Schema[AudienceSegmentUpdate] = Schema.derived

case class RoleUpdateDto(
  roleId: Option[ProjectRoleId],
  roleTypeId: ProjectRoleTypeId,
  placesCount: Int,
  minPlacesCount: Int,
  metaDescription: String
)

object RoleUpdateDto:
  given Decoder[RoleUpdateDto] = deriveDecoder[RoleUpdateDto]
  given Encoder[RoleUpdateDto] = deriveEncoder[RoleUpdateDto]
  given Schema[RoleUpdateDto] = Schema.derived[RoleUpdateDto]
