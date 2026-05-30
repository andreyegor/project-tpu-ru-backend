package ru.tpu.project.core.service.projectRoleType

import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId

case class CreateProjectRoleTypeRequest(name: String)
case class UpdateProjectRoleTypeRequest(id: ProjectRoleTypeId, name: String)