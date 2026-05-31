package ru.tpu.project.core.domain.project.usecase.dto

import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId

sealed trait DtoProjectDetailsUpdate

object DtoProjectDetailsUpdate:
  case class Study(title: String, description: String, problem: String, goal: String, mvp: List[String]) extends DtoProjectDetailsUpdate
  case class Case(title: String, description: String, problem: String, context: String, audience: String, requirements: List[String], mvp: List[String]) extends DtoProjectDetailsUpdate
  case class Real(title: String, description: String, productVision: String, projectGoal: String, businessGoal: String, audience: String, requirements: List[String], metrics: List[String]) extends DtoProjectDetailsUpdate

case class RoleUpdateData(
  placesCount: Int,
  minPlacesCount: Int,
  roleTypeId: ProjectRoleTypeId,
  metaDescription: String
)
