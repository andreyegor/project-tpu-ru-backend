package ru.tpu.project.core.service.partner

import ru.tpu.project.core.domain.common.strings.LimitedString

case class CreatePartnerRequest(
  name: String,
  profilePicture: Option[LimitedString[0,255]]
)
