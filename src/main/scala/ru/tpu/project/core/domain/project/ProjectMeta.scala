package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectMeta(
    title: SafeString[4, 64],
    description: SafeString[4, 512],
    preconditions: SafeString[4, 512],
    targetAudience: SafeString[4, 512],
    goal: SafeString[4, 512],
    buisnessGoal: SafeString[4, 512],
    plan: SafeString[4, 512]
)
