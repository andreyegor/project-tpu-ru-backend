package ru.tpu.project.core.domain.project.usecase.dto

sealed trait DtoProjectUpdate

object DtoProjectUpdate:
  case class Study(title: String, description: String, problem: String, goal: String, mvp: List[String]) extends DtoProjectUpdate
  case class Case(title: String, description: String, problem: String, context: String, audience: String, requirements: List[String], mvp: List[String]) extends DtoProjectUpdate
  case class Real(title: String, description: String, productVision: String, projectGoal: String, businessGoal: String, audience: String, requirements: List[String], metrics: List[String]) extends DtoProjectUpdate

case class RoleUpdateData(
  placesCount: Int,
  minPlacesCount: Int,
  metaName: String,
  metaDescription: String
)