package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectRoleType(
  id: ProjectRoleTypeId,
  name: SafeString[2, 64]
)
