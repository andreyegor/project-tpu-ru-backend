package ru.tpu.project.core.domain.project.role.application

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectRoleApplicationMeta(
    description: SafeString[4, 256]
)
