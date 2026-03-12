package ru.tpu.project.core.domain.user

import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.roles.UserCapability
case class User(
    userId: UserId,
    email: Email,
    profilePicture: LimitedString[0, 2047],
    capabilities: Set[UserCapability],
    meta: UserMeta
)
