package ru.tpu.project.core.domain.project.platform

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.strings.Link

case class ProjectPlatformLink(
  platformId: PlatformId,
  url: Link
)

object ProjectPlatformLink:
  given Encoder[ProjectPlatformLink] = deriveEncoder
  given Decoder[ProjectPlatformLink] = deriveDecoder
  given Schema[ProjectPlatformLink] = Schema.derived
