package ru.tpu.project.core.domain.notification

import doobie.Meta
import io.circe.Decoder
import io.circe.Encoder
import ru.tpu.project.core.domain.common.id.NanoId
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.Schema

opaque type NotificationId = NanoId[16]

object NotificationId:

  def unsafe(s: String): NotificationId =
    NanoId.unsafe(s)

  def fromString(s: String): Option[NotificationId] =
    NanoId.fromString(s)

  def random: NotificationId =
    NanoId.random

  extension (id: NotificationId) def value: String = id.asInstanceOf[String]

  given Decoder[NotificationId] =
    Decoder.decodeString.map(NotificationId.unsafe)
  given Encoder[NotificationId] =
    Encoder.encodeString.contramap(_.value)

  given Schema[NotificationId] = Schema.string
    .description("Уникальный идентификатор уведомления (NanoId, 16 символов, " +
      "алфавит: \"0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz-\")\")")
    .format("nanoid")

  given Codec[String, NotificationId, CodecFormat.TextPlain] =
    Codec.string.map(NotificationId.unsafe)(_.value)

  given Meta[NotificationId] = Meta[String].imap(unsafe)(_.value)
