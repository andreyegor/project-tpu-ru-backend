package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import scala.util.Try
import sttp.tapir.Schema

enum ProjectStatus:
  case Pending
  case Active
  case Completed
  case Archived

object ProjectStatus:
  given Encoder[ProjectStatus] = Encoder.encodeString.contramap(_.toString)

  given Decoder[ProjectStatus] = Decoder.decodeString.emap { str =>
    Try(ProjectStatus.valueOf(str)).toEither.left.map(_ => s"Invalid ProjectStatus: $str")
  }

  given Schema[ProjectStatus] = Schema.derivedEnumeration()
