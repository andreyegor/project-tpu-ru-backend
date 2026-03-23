package ru.tpu.project.core.domain.session

import io.circe.Decoder
import io.circe.Encoder

import ru.tpu.project.core.algebra.crypto.Hasher
import ru.tpu.project.core.domain.session.SessionRefreshTokenHash

opaque type SessionRefreshToken = String
object SessionRefreshToken:
  def apply(t: String): SessionRefreshToken = t
  extension (r: SessionRefreshToken)
    def value: String = r
    def hash(using Hasher) = SessionRefreshTokenHash(r)
    def verify(h: SessionRefreshTokenHash)(using Hasher) = h.verify(r)

  given Decoder[SessionRefreshToken] =
    Decoder.decodeString.map(SessionRefreshToken(_))
  given Encoder[SessionRefreshToken] =
    Encoder.encodeString.contramap(_.value.toString)
