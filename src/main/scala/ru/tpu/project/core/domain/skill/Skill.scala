package ru.tpu.project.core.domain.skill

import io.circe.Decoder
import io.circe.Encoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.SafeString

case class Skill(skillId: SkillId, skillName: SafeString[0, 128]) derives Encoder, Decoder

object Skill:
  given Schema[Skill] = Schema.derived
