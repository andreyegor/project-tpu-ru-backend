package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.role._
import ru.tpu.project.core.domain.user.UserId

case class ProjectRole private (
  roleId: ProjectRoleId,
  placesCount: Int,
  minPlacesCount: Int,
  places: Set[UserId],
  meta: ProjectRoleMeta,
)

object ProjectRole:
  def create(
    roleId: ProjectRoleId,
    placesCount: Int,
    minPlacesCount: Int,
    places: Set[UserId],
    meta: ProjectRoleMeta,
  ) =
    if minPlacesCount <= placesCount then
      Right(new ProjectRole(
        roleId,
        placesCount,
        minPlacesCount,
        places,
        meta,
      ))
    else
      Left(ValidationError.Invalid("INVALID_ROLE", "minPlacesCount should be less or equal placesCount"))
