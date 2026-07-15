package ru.tpu.project.core.domain.score

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.sprint.SprintId
import ru.tpu.project.core.domain.project.sprint.WeekNumber
import ru.tpu.project.core.domain.user.UserId

enum TransactionType:
  case EarnedFromSprint(sprintId: SprintId, weekNumber: WeekNumber)

  case AdminAdjustment(reason: String, adminId: UserId)

object TransactionType:
  given Encoder[TransactionType] = deriveEncoder[TransactionType]
  given Decoder[TransactionType] = deriveDecoder[TransactionType]
  given Schema[TransactionType] = Schema.derived[TransactionType]

case class ScoreTransaction(
  id: TransactionId,
  studentId: UserId,
  amount: ScoreAmount,
  isCredit: Boolean,
  transactionType: TransactionType,
  createdAt: java.time.Instant
)

object ScoreTransaction:
  given Encoder[ScoreTransaction] = deriveEncoder[ScoreTransaction]
  given Decoder[ScoreTransaction] = deriveDecoder[ScoreTransaction]
  given Schema[ScoreTransaction] = Schema.derived[ScoreTransaction]
