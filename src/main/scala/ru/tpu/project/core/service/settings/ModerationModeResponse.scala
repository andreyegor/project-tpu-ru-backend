package ru.tpu.project.core.service.settings

import ru.tpu.project.core.domain.settings.ModerationMode
import sttp.tapir.Schema

case class ModerationModeResponse(mode: ModerationMode)

object ModerationModeResponse:
  given Schema[ModerationModeResponse] = Schema.derived[ModerationModeResponse]