package ru.tpu.project.core.service.score

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.*
import ru.tpu.project.core.domain.user.UserId
import sttp.tapir.Schema

case class StudentScoreResponse(
  userId: UserId,
  totalScore: Int
)

object StudentScoreResponse:
  given Encoder[StudentScoreResponse] = deriveEncoder[StudentScoreResponse]
  given Decoder[StudentScoreResponse] = deriveDecoder[StudentScoreResponse]
  given Schema[StudentScoreResponse] = Schema.derived[StudentScoreResponse]
