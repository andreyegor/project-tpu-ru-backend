package ru.tpu.project.core.algebra.repository.partner

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartner

trait PartnerRepository[F[_]]:
  def findAll(): EitherT[F, RepositoryError, List[ProjectPartner]]
  def createOrUpdate(p: ProjectPartner): EitherT[F, RepositoryError, ProjectPartner]
