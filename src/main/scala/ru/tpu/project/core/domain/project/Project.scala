package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project._
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.user.UserId

final case class Project(
    id: ProjectId,
    ownerId: UserId,
    projectPartnerId: ProjectPartnerId,
    status: ProjectStatus,
    checkpoints: Set[ProjectCheckpoint],
    roles: Set[ProjectRole],
    tags: Set[ProjectTag],
    isCommercial: Boolean,
    meta: ProjectMeta
)
