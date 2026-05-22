package ru.tpu.project.core.algebra.repository.project

import cats.data.EitherT

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.Project
import ru.tpu.project.core.domain.project.ProjectId

trait ProjectRepository[F[_]]:
  def create(project: CreateProjectPayload): EitherT[F, RepositoryError, Unit]

  def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]]

  // todo PATCH
  // def update(id: ProjectId, dto: DtoProjectUpdate): EitherT[F, RepositoryError, Unit]
