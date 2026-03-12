package ru.tpu.project.core.domain.uniapi

import ru.tpu.project.core.domain.common.strings._
import ru.tpu.project.core.domain.user.UserId

case class ApiUserData(
    userId: UserId,
    email: Email,
    firstName: LimitedString[1, 128],
    lastName: LimitedString[1, 128]
)
