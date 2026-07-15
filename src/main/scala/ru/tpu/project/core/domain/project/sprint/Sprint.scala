package ru.tpu.project.core.domain.project.sprint

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*
import sttp.tapir.Schema

import java.time.LocalDate
import java.time.YearMonth

import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId

case class Sprint private (
  sprintId: SprintId,
  projectId: ProjectId,
  startDate: LocalDate,
  endDate: LocalDate
)

object Sprint:
  def create(
    sprintId: SprintId,
    projectId: ProjectId,
    startDate: LocalDate,
    endDate: LocalDate
  ): Either[AppError, Sprint] =
    if (!startDate.isAfter(endDate)) then
      Right(new Sprint(sprintId, projectId, startDate, endDate))
    else
      Left(ValidationError.Invalid("INVALID_SPRINT_DATES", "Дата начала спринта не может быть позже даты окончания"))

  def calculateDefaultSprints(
    projectId: ProjectId,
    yearMonth: YearMonth
  ): Either[AppError, (Sprint, Sprint)] =
    val firstDay = yearMonth.atDay(1)
    val lastDay = yearMonth.atEndOfMonth()

    val sprint1End = midDay(yearMonth)
    val sprint2Start = sprint1End.plusDays(1)

    for {
      s1 <- create(SprintId.random, projectId, firstDay, sprint1End)
      s2 <- create(SprintId.random, projectId, sprint2Start, lastDay)
    } yield (s1, s2)

  private def midDay(yearMonth: YearMonth): LocalDate =
    val daysInMonth = yearMonth.lengthOfMonth()
    val rawMid = yearMonth.atDay(daysInMonth / 2)
    rawMid.getDayOfWeek match
      case java.time.DayOfWeek.SATURDAY => rawMid.minusDays(1)
      case java.time.DayOfWeek.SUNDAY => rawMid.minusDays(2)
      case _ => rawMid

  given Encoder[Sprint] = deriveEncoder[Sprint]
  given Decoder[Sprint] = deriveDecoder[Sprint]
  given Schema[Sprint] = Schema.derived[Sprint]
