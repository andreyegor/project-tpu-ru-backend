package ru.tpu.project.core.service.settings

import ru.tpu.project.core.domain.settings.ModerationMode
import sttp.tapir.Schema

case class UpdateModerationModeRequest(mode: ModerationMode)

object UpdateModerationModeRequest:
  given Schema[UpdateModerationModeRequest] = Schema.derived[UpdateModerationModeRequest]