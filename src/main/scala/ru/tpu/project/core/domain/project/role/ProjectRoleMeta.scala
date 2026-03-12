package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectRoleMeta(
    name: SafeString[4, 64],
    description: SafeString[4, 512]
)
