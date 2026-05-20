package ru.tpu.project.core.service.project

import ru.tpu.project.core.domain.project.role.ProjectRoleId

sealed trait UpdateProjectRequest:
  def title: String
  def description: String
  def roles: List[RoleUpdateDto]

object UpdateProjectRequest:

  case class Study(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
    problem: String,
    goal: String,
    mvp: List[String]
  ) extends UpdateProjectRequest

  case class Case(
    title: String,
    description: String,
    roles: List[RoleUpdateDto],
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
    productVision: String,
    projectGoal: String,
    businessGoal: String,
    audience: String,
    requirements: List[String],
    metrics: List[String]
  ) extends UpdateProjectRequest


case class RoleUpdateDto(
  roleId: Option[ProjectRoleId],
  placesCount: Int,
  minPlacesCount: Int,
  metaName: String,
  metaDescription: String
)