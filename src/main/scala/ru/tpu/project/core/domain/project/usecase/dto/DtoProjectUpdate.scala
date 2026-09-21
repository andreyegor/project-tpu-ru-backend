package ru.tpu.project.core.domain.project.usecase.dto

import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.platform.ProjectPlatformLink
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.tag.ProjectTagId

// Все поля Option — только заполненные будут применены в БД.
// None = не трогать соответствующий аспект проекта
case class DtoProjectUpdate(
  details: Option[DtoProjectDetailsUpdate],
  rolesToInsert: Option[List[RoleUpdateData]],
  rolesToUpdate: Option[List[(ProjectRoleId, RoleUpdateData)]],
  roleIdsToDelete: Option[Set[ProjectRoleId]],
  primaryTagId: Option[ProjectTagId],
  tagsToInsert: Option[Set[ProjectTagId]],
  tagsToDelete: Option[Set[ProjectTagId]],
  repository: Option[List[ProjectPlatformLink]],
  taskTracker: Option[List[ProjectPlatformLink]],
  otherPlatforms: Option[List[ProjectPlatformLink]],
  customCheckpoints: Option[List[ProjectCheckpoint]]
)
