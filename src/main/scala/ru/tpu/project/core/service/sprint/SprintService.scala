package ru.tpu.project.core.service.sprint

import cats.data.EitherT
import cats.effect.Sync
import cats.syntax.all.*
import java.time.LocalDate
import java.time.YearMonth

import ru.tpu.project.core.algebra.repository.sprint.SprintRepository
import ru.tpu.project.core.domain.error.{AppError, ValidationError}
import ru.tpu.project.core.domain.project.sprint.Sprint

trait SprintService[F[_]]:
  def getCurrentSprints: EitherT[F, AppError, List[SprintResponse]]
  def getSprintsByMonth(yearOpt: Option[Int], monthOpt: Option[Int]): EitherT[F, AppError, List[SprintResponse]]

object SprintService:
  def impl[F[_]: Sync](sprintRepo: SprintRepository[F]): SprintService[F] =
    new SprintService[F]:

      private def getOrGenerateSprintsForMonth(year: Int, month: Int): EitherT[F, AppError, List[Sprint]] =
        sprintRepo.findByMonth(year, month).leftWiden[AppError].flatMap { sprints =>
          if (sprints.nonEmpty) EitherT.pure[F, AppError](sprints)
          else
            val yearMonth = YearMonth.of(year, month)
            EitherT.fromEither[F](Sprint.calculateDefaultSprints(yearMonth)).flatMap { case (s1, s2) =>
              val calculated = List(s1, s2)
              sprintRepo.save(calculated).leftWiden[AppError].as(calculated)
            }
        }

      override def getCurrentSprints: EitherT[F, AppError, List[SprintResponse]] =
        for {
          today <- EitherT.rightT[F, AppError](LocalDate.now())
          sprints <- sprintRepo.findCurrentSprints(today).leftWiden[AppError]
          currentSprints <- if (sprints.nonEmpty) EitherT.pure[F, AppError](sprints)
                            else
                              getOrGenerateSprintsForMonth(today.getYear, today.getMonthValue).map { generated =>
                                generated.filter(s => !today.isBefore(s.startDate) && !today.isAfter(s.endDate))
                              }
        } yield currentSprints.map(s => SprintResponse.fromSprint(s, isCurrent = true))

      override def getSprintsByMonth(
        yearOpt: Option[Int],
        monthOpt: Option[Int]
      ): EitherT[F, AppError, List[SprintResponse]] =
        for {
          today <- EitherT.rightT[F, AppError](LocalDate.now())

          year <- EitherT.fromEither[F](yearOpt match {
            case Some(y) if y <= 0 => Left(ValidationError.Invalid("INVALID_YEAR", "Year must be a positive integer"))
            case Some(y) if y < today.getYear - 1 || y > today.getYear + 1 => 
              Left(ValidationError.Invalid("INVALID_YEAR", s"Year must be within 1 year of the current year (${today.getYear})"))
            case Some(y) => Right(y)
            case None => Right(today.getYear)
          })

          month <- EitherT.fromEither[F](monthOpt match {
            case Some(m) if m < 1 || m > 12 => Left(ValidationError.Invalid("INVALID_MONTH", "Month must be between 1 and 12"))
            case Some(m) => Right(m)
            case None => Right(today.getMonthValue)
          })

          sprints <- getOrGenerateSprintsForMonth(year, month)

        } yield sprints.map { s =>
          val isCurrent = !today.isBefore(s.startDate) && !today.isAfter(s.endDate)
          SprintResponse.fromSprint(s, isCurrent)
        }