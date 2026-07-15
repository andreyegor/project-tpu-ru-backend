package ru.tpu.project.core.domain.project.sprint

import doobie.Meta
import io.circe.Decoder
import io.circe.Encoder
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.id.NanoId

opaque type SprintId = NanoId[16]

object SprintId:

  def unsafe(s: String): SprintId =
    NanoId.unsafe(s)

  def fromString(s: String): Option[SprintId] =
    NanoId.fromString(s)

  def random: SprintId =
    NanoId.random

  extension (id: SprintId) def value: String = id.asInstanceOf[String]

  given Decoder[SprintId] =
    Decoder.decodeString.map(SprintId.unsafe)
  given Encoder[SprintId] =
    Encoder.encodeString.contramap(_.value)

  given Schema[SprintId] = Schema.string
    .description("Уникальный идентификатор спринта (NanoId, 16 символов, " +
      "алфавит: \"0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz-\")\")")
    .format("nanoid")

  given Codec[String, SprintId, CodecFormat.TextPlain] =
    Codec.string.map(SprintId.unsafe)(_.value)

  given Meta[SprintId] = Meta[String].imap(unsafe)(_.value)
