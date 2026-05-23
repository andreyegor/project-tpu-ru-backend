package ru.tpu.project.core.service.project

import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.tag.ProjectTagId

sealed trait UpdateProjectRequest:
  def title: String
  def description: String
  def roles: List[RoleUpdateDto]
  def tagIds: Set[ProjectTagId]

object UpdateProjectRequest:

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


case class RoleUpdateDto(
  roleId: Option[ProjectRoleId],
  placesCount: Int,
  minPlacesCount: Int,
  metaName: String,
  metaDescription: String
)