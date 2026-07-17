package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.implicits.toFunctorOps
import cats.implicits.toTraverseOps
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*

import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.sprint.SprintRepository
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.sprint.Sprint
import ru.tpu.project.core.domain.project.sprint.SprintId

object SprintDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): SprintRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)

    new SprintRepository[F]:

      private given Read[Sprint] = Read[(SprintId, LocalDate, LocalDate)].map { case (id, start, end) =>
        Sprint.create(id, start, end).fold(err => throw err, identity)
      }

      override def findCurrentSprints(today: LocalDate): EitherT[F, RepositoryError, List[Sprint]] =
        val query = sql"""
          SELECT sprint_id, start_date, end_date
          FROM sprints
          WHERE start_date <= $today AND end_date >= $today
          ORDER BY start_date ASC
        """.query[Sprint].to[List]

        runDoobie(query)

      override def findByMonth(year: Int, month: Int): EitherT[F, RepositoryError, List[Sprint]] =
        val query = sql"""
          SELECT sprint_id, start_date, end_date
          FROM sprints
          WHERE EXTRACT(YEAR FROM start_date)::int = $year AND EXTRACT(MONTH FROM start_date)::int = $month
          ORDER BY start_date ASC
        """.query[Sprint].to[List]

        runDoobie(query)

      override def save(sprints: List[Sprint]): EitherT[F, RepositoryError, Unit] =
        if (sprints.isEmpty) EitherT.pure(())
        else
          val transaction = sprints.traverse { s =>
            sql"""
              INSERT INTO sprints (sprint_id, start_date, end_date)
              VALUES (${s.sprintId.value}, ${s.startDate}, ${s.endDate})
              ON CONFLICT (sprint_id) DO NOTHING
            """.update.run
          }.void
          runDoobie(transaction)
