package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectMeta(
  title: SafeString[1, 64],
  description: SafeString[1, 512],
)
