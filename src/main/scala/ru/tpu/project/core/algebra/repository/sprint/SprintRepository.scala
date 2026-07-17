package ru.tpu.project.core.algebra.repository.sprint

import cats.data.EitherT
import java.time.LocalDate

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.sprint.Sprint

trait SprintRepository[F[_]]:
  def findByProjectsAndDate(projectIds: List[ProjectId], date: LocalDate): EitherT[F, RepositoryError, List[Sprint]]
  def findByProjectsAndMonth(projectIds: List[ProjectId], year: Int, month: Int): EitherT[F, RepositoryError, List[Sprint]]
