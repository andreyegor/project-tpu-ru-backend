package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import ru.tpu.project.core.domain.project.role.ProjectRoleMeta
import ru.tpu.project.core.domain.skill.Skill
import sttp.tapir.Schema

case class CreateProjectRolePayload(
  placesCount: Int,
  minPlacesCount: Int,
  meta: ProjectRoleMeta,
  skills: Set[Skill] = Set.empty
) derives Encoder, Decoder, Schema
