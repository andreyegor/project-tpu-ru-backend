package ru.tpu.project.core.domain.project.usecase.dto

import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId

sealed trait DtoProjectDetailsUpdate:
  def title: String
  def description: String

object DtoProjectDetailsUpdate:
  case class Study(
    title: String,
    description: String,
    prerequisites: String,
    projectGoal: String,
    keyFunctionality: List[String]
  ) extends DtoProjectDetailsUpdate

  case class Case(
    title: String,
    description: String,
    prerequisites: String,
    audience: List[DtoAudienceSegmentUpdate],
    projectGoal: String,
    functional: List[String],
    problemStatement: String
  ) extends DtoProjectDetailsUpdate

  case class Real(
    title: String,
    description: String,
    productVision: String,
    audience: List[DtoAudienceSegmentUpdate],
    projectGoal: String,
    businessGoal: String,
    functional: List[String],
    nonFunctional: List[String],
    businessMetrics: List[String],
    projectPlan: List[String]
  ) extends DtoProjectDetailsUpdate

case class DtoAudienceSegmentUpdate(
  title: String,
  minAge: Option[Int],
  maxAge: Option[Int],
  description: String
)

case class RoleUpdateData(
  placesCount: Int,
  minPlacesCount: Int,
  roleTypeId: ProjectRoleTypeId,
  metaDescription: String
)
