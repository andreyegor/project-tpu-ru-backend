package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.role.ProjectRoleMeta
import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId
import ru.tpu.project.core.domain.skill.Skill

case class CreateProjectRolePayload(
  roleTypeId: ProjectRoleTypeId,
  placesCount: Int,
  minPlacesCount: Int,
  meta: ProjectRoleMeta,
  skills: Set[Skill] = Set.empty
) derives Encoder, Decoder, Schema
