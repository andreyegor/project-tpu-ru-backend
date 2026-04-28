package ru.tpu.project.core.domain.project

import io.circe.{Decoder, Encoder}
import sttp.tapir.Schema

import scala.util.Try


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