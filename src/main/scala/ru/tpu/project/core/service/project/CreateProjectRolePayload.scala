package ru.tpu.project.core.service.project

import io.circe.{Decoder, Encoder}
import ru.tpu.project.core.domain.project.role.ProjectRoleMeta

case class CreateProjectRolePayload(
                                     placesCount: Int,
                                     minPlacesCount: Int,
                                     meta: ProjectRoleMeta
                                   ) derives Encoder, Decoder