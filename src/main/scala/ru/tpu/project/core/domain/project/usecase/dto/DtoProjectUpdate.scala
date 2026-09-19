package ru.tpu.project.core.domain.project.usecase.dto

import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.platform.ProjectPlatformLink
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.tag.ProjectTagId

case class DtoProjectUpdate(
  details: DtoProjectDetailsUpdate,
  rolesToInsert: List[RoleUpdateData],
  rolesToUpdate: List[(ProjectRoleId, RoleUpdateData)],
  roleIdsToDelete: Set[ProjectRoleId],
  primaryTagId: ProjectTagId,
  tagsToInsert: Set[ProjectTagId],
  tagsToDelete: Set[ProjectTagId],
  repository: List[ProjectPlatformLink],
  taskTracker: List[ProjectPlatformLink],
  otherPlatforms: List[ProjectPlatformLink],
  customCheckpoints: List[ProjectCheckpoint]
)
