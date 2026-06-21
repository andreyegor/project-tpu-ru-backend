package ru.tpu.project.core.domain.user.usecase.dto

import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.skill.SkillId

case class DtoUserUpdateMeta(
  firstName: Option[LimitedString[1, 128]] = None,
  lastName: Option[LimitedString[1, 128]] = None,
  bio: Option[SafeString[0, 512]] = None,
  skillIds: Option[List[SkillId]] = None
)
