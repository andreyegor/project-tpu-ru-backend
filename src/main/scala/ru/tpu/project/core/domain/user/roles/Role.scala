package ru.tpu.project.core.domain.user.roles

trait Role:
  def capabilities: Set[UserCapability]
