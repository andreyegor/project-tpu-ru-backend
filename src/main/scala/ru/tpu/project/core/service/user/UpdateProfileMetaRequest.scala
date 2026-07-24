package ru.tpu.project.core.service.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder

import ru.tpu.project.core.domain.common.strings.Link
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.user.UserMessengers
import ru.tpu.project.core.domain.user.usecase.dto.UserRoleTypeSkillIds

case class UpdateProfileMetaRequest(
  bio: Option[SafeString[0, 512]] = None,
  skills: Option[List[UserRoleTypeSkillIds]] = None,
  messengers: Option[UserMessengers] = None,
  portfolioLink: Option[Option[Link]] = None
)
object UpdateProfileMetaRequest:
  given Encoder[UpdateProfileMetaRequest] = deriveEncoder
  given Decoder[UpdateProfileMetaRequest] = deriveDecoder
