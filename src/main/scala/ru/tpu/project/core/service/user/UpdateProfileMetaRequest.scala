package ru.tpu.project.core.service.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder

import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.skill.SkillId

case class UpdateProfileMetaRequest(
  bio: Option[SafeString[0, 512]] = None,
  skillIds: Option[List[SkillId]] = None
)
object UpdateProfileMetaRequest:
  given Encoder[UpdateProfileMetaRequest] = deriveEncoder
  given Decoder[UpdateProfileMetaRequest] = deriveDecoder
