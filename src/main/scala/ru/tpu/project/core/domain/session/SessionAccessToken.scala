package ru.tpu.project.core.domain.session

import io.circe.Decoder
import io.circe.Encoder

opaque type SessionAccessToken = String
object SessionAccessToken:
  def apply(t: String): SessionAccessToken = t
  extension (a: SessionAccessToken) def value: String = a

  given Decoder[SessionAccessToken] =
    Decoder.decodeString.map(SessionAccessToken(_))
  given Encoder[SessionAccessToken] =
    Encoder.encodeString.contramap(_.value.toString)
