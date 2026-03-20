package ru.tpu.project.core.domain.project.role.application

import java.time.Instant

import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.user.UserId

case class ProjectRoleApplication(
  applicationID: ProjectRoleApplicationId,
  studentID: UserId,
  roleID: ProjectRoleId,
  projectID: ProjectId,
  modifiedAt: Instant,
  status: ProjectRoleApplicationStatus,
  meta: ProjectRoleApplicationMeta
)
