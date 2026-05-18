package ru.tpu.project.core.domain.skill

import io.circe.{Decoder, Encoder}
import ru.tpu.project.core.domain.common.strings.SafeString
import sttp.tapir.Schema

case class Skill(skillId: SkillId, skillName: SafeString[0, 128]) derives Encoder, Decoder

object Skill:
  given Schema[Skill] = Schema.derived
