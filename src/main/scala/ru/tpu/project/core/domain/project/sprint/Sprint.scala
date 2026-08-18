package ru.tpu.project.core.domain.project.sprint

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*
import sttp.tapir.Schema

import java.time.LocalDate
import java.time.YearMonth

import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.ValidationError

case class Sprint private (
  sprintId: SprintId,
  startDate: LocalDate,
  endDate: LocalDate
)

object Sprint:
  def create(
    sprintId: SprintId,
    startDate: LocalDate,
    endDate: LocalDate
  ): Either[AppError, Sprint] =
    if !startDate.isAfter(endDate) then
      Right(new Sprint(sprintId, startDate, endDate))
    else
      Left(ValidationError.Invalid("INVALID_SPRINT_DATES", "Дата начала спринта не может быть позже даты окончания"))

  given Encoder[Sprint] = deriveEncoder[Sprint]
  given Decoder[Sprint] = deriveDecoder[Sprint]
  given Schema[Sprint] = Schema.derived[Sprint]
