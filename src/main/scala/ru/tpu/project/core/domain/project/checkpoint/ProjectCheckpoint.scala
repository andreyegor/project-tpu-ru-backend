package ru.tpu.project.core.domain.project.checkpoint

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.common.strings.SafeString
import sttp.tapir.Schema

import java.time.LocalDate
import java.time.format.DateTimeFormatter

case class ProjectCheckpoint(
  title: SafeString[0, 255],
  deadline: LocalDate
)

object ProjectCheckpoint:
  private val fmt = DateTimeFormatter.ISO_LOCAL_DATE

  given Encoder[LocalDate] = Encoder.encodeString.contramap(_.format(fmt))
  given Decoder[LocalDate] = Decoder.decodeString.emap { s =>
    scala.util.Try(LocalDate.parse(s, fmt)).toEither.left.map(_.getMessage)
  }
  given Schema[LocalDate] = Schema.string.format("date")
    .map((s: String) => scala.util.Try(LocalDate.parse(s, fmt)).toOption)(_.format(fmt))

  given Encoder[ProjectCheckpoint] = deriveEncoder
  given Decoder[ProjectCheckpoint] = deriveDecoder
  given Schema[ProjectCheckpoint]  = Schema.derived
