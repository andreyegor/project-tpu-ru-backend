package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder
import scala.util.Try
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.DecodeResult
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

  given Codec[String, ProjectStatus, CodecFormat.TextPlain] =
    Codec.string.mapDecode(s =>
      Try(ProjectStatus.valueOf(s)).toEither match
        case Right(v) => DecodeResult.Value(v)
        case Left(_)  => DecodeResult.Mismatch(s, s"Invalid ProjectStatus: $s")
    )(_.toString)
