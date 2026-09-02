package ru.tpu.project.core.algebra.repository.sprint

import cats.data.EitherT

import java.time.LocalDate

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.sprint.SprintId
import ru.tpu.project.core.domain.project.sprint.WeekNumber
import ru.tpu.project.core.domain.project.sprint.WorkHours
import ru.tpu.project.core.domain.user.UserId

trait SprintStudentHoursRepository[F[_]]:
  def upsertHours(
    sprintId: SprintId,
    projectId: ProjectId,
    studentId: UserId,
    weekNumber: WeekNumber,
    hours: WorkHours
  ): EitherT[F, RepositoryError, Option[WorkHours]]

  def findHoursForSprint(
    sprintId: SprintId,
    projectId: ProjectId
  ): EitherT[F, RepositoryError, List[(UserId, WeekNumber, WorkHours)]]

  def findActiveStudentIds(
    projectId: ProjectId
  ): EitherT[F, RepositoryError, List[UserId]]

  def hasUngradedPastSprints(
    projectId: ProjectId,
    activeStudentIds: List[UserId],
    currentDate: LocalDate
  ): EitherT[F, RepositoryError, Boolean]
