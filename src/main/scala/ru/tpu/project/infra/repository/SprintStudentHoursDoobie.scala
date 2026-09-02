package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*

import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.sprint.SprintStudentHoursRepository
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.sprint.SprintId
import ru.tpu.project.core.domain.project.sprint.WeekNumber
import ru.tpu.project.core.domain.project.sprint.WorkHours
import ru.tpu.project.core.domain.user.UserId

object SprintStudentHoursDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): SprintStudentHoursRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)

    new SprintStudentHoursRepository[F]:

      override def upsertHours(
        sprintId: SprintId,
        projectId: ProjectId,
        studentId: UserId,
        weekNumber: WeekNumber,
        hours: WorkHours
      ): EitherT[F, RepositoryError, Option[WorkHours]] =
        val prevQuery = sql"""
          SELECT hours_worked
          FROM sprint_student_hours
          WHERE sprint_id = $sprintId
            AND project_id = $projectId
            AND student_id = $studentId
            AND week_number = $weekNumber
        """.query[WorkHours].option

        val upsertQuery = sql"""
          INSERT INTO sprint_student_hours (sprint_id, project_id, student_id, week_number, hours_worked)
          VALUES ($sprintId, $projectId, $studentId, $weekNumber, $hours)
          ON CONFLICT (sprint_id, project_id, student_id, week_number)
          DO UPDATE SET hours_worked = EXCLUDED.hours_worked
        """.update.run

        runDoobie(for {
          prev <- prevQuery
          _    <- upsertQuery
        } yield prev)

      override def findHoursForSprint(
        sprintId: SprintId,
        projectId: ProjectId
      ): EitherT[F, RepositoryError, List[(UserId, WeekNumber, WorkHours)]] =
        val query = sql"""
          SELECT student_id, week_number, hours_worked
          FROM sprint_student_hours
          WHERE sprint_id = $sprintId AND project_id = $projectId
        """.query[(UserId, WeekNumber, WorkHours)].to[List]

        runDoobie(query)

      override def findActiveStudentIds(
        projectId: ProjectId
      ): EitherT[F, RepositoryError, List[UserId]] =
        val query = sql"""
          SELECT DISTINCT p.user_id
          FROM project_role_places p
          JOIN project_roles r ON r.role_id = p.role_id
          WHERE r.project_id = $projectId
        """.query[UserId].to[List]

        runDoobie(query)

      override def hasUngradedPastSprints(
        projectId: ProjectId,
        activeStudentIds: List[UserId],
        currentDate: LocalDate
      ): EitherT[F, RepositoryError, Boolean] =
        if activeStudentIds.isEmpty then EitherT.rightT[F, RepositoryError](false)
        else
          val studentIdValues = activeStudentIds.map(_.value)

          // CROSS JOIN даёт таблицу, в которой каждому студенту соответствуют записи по каждому спринту и все рабочие недели (1 и 2)
          // Далее накладываются реальные часы из БД
          // Если после джоина реальная оценка не найдена - значит наставник забыл проставить часы, и возвращается true

          val query = sql"""
            SELECT EXISTS (
              SELECT 1
              FROM sprints s
              CROSS JOIN unnest($studentIdValues) AS st(student_id)
              CROSS JOIN (VALUES (1), (2)) AS w(week_number)
              LEFT JOIN sprint_student_hours h
                ON h.sprint_id = s.sprint_id
               AND h.project_id = $projectId
               AND h.student_id = st.student_id
               AND h.week_number = w.week_number
              WHERE s.end_date < $currentDate
                AND h.hours_worked IS NULL
            )
          """.query[Boolean].unique

          runDoobie(query)
