package ru.tpu.project.core.algebra.repository.partner

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartner

import java.util.UUID

trait PartnerRepository[F[_]]:
  def find(id: UUID): EitherT[F, RepositoryError, Option[ProjectPartner]]
  def create(p: ProjectPartner): EitherT[F, RepositoryError, ProjectPartner]
