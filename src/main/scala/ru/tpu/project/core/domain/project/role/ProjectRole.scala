package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.project.role._
import ru.tpu.project.core.domain.user.UserId

trait ProjectRole {
  def roleID: ProjectRoleId
  def meta: ProjectRoleMeta
}

case class OpenRole(
    roleID: ProjectRoleId,
    meta: ProjectRoleMeta
) extends ProjectRole

case class AssignedRole(
    roleID: ProjectRoleId,
    userID: UserId,
    meta: ProjectRoleMeta
) extends ProjectRole
