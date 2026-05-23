package ru.tpu.project.core.domain.project.tag

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.strings.SafeString
import sttp.tapir.Schema

case class ProjectTag(
                tagId: ProjectTagId,
                tagName: SafeString[1, 64]
              )

object ProjectTag:
  given Encoder[ProjectTag] = deriveEncoder
  given Decoder[ProjectTag] = deriveDecoder
  given Schema[ProjectTag] = Schema.derived