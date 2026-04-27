package ru.tpu.project.core.service.partner

import ru.tpu.project.core.domain.common.strings.Link

import java.util.UUID

case class PartnerResponse(
  id: UUID,
  name: String,
  profilePicture: Option[Link]
)
