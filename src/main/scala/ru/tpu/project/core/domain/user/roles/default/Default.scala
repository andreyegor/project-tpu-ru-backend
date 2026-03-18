package ru.tpu.project.core.domain.user.roles.default

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles._

case class Default(
  userId: UserId
) extends Role:
  val capabilities = Default.capabilities

object Default extends Role:
  val capabilities: Set[UserCapability] = Set(
    UserCapability.CanUpdateEmailByApi,
    UserCapability.CanUpdateFullNameByApi,
    UserCapability.CanUpdateProfileDescription
  )
