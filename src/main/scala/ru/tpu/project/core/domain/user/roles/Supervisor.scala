package ru.tpu.project.core.domain.user.roles

import ru.tpu.project.core.domain.project.ProjectId

trait Supervisor extends Control:
  def projects: Set[ProjectId]
