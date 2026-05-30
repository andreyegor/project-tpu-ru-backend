package ru.tpu.project.core.domain.project.role

import ru.tpu.project.core.domain.common.id.NanoId

opaque type ProjectRoleTypeId = NanoId[16]

object ProjectRoleTypeId:
  def random: ProjectRoleTypeId = ProjectRoleTypeId(NanoId.random[16])

  def unsafe(s: String): ProjectRoleTypeId =
    NanoId.unsafe(s)

  extension (id: ProjectRoleTypeId) def value: String = id.asInstanceOf[String]


