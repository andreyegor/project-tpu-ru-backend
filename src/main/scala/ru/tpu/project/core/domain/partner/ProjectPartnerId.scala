package ru.tpu.project.core.domain.partner

import java.util.UUID

case class ProjectPartnerId(
    value: UUID,
    verbose: Option[String]
)
