package ru.tpu.project.core.domain.partner

import ru.tpu.project.core.domain.common.strings.Link
import ru.tpu.project.core.domain.common.strings.SafeString

case class ProjectPartner(
  projectPartnerId: ProjectPartnerId,
  name: SafeString[0, 127],
  profilePicture: Option[Link]
)
