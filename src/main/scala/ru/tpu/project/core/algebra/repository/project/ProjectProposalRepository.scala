package ru.tpu.project.core.algebra.repository.project

import cats.data.EitherT

import java.time.Instant

import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.proposal.ProjectUpdateProposal
import ru.tpu.project.core.domain.project.proposal.ProposalId
import ru.tpu.project.core.domain.project.proposal.ProposalStatus
import ru.tpu.project.core.domain.user.UserId

trait ProjectProposalRepository[F[_]]:
  def createOrUpdatePending(proposal: ProjectUpdateProposal): EitherT[F, RepositoryError, ProposalId]
  def findPendingByProject(projectId: ProjectId): EitherT[F, RepositoryError, Option[ProjectUpdateProposal]]
  def findById(id: ProposalId): EitherT[F, RepositoryError, Option[ProjectUpdateProposal]]
  def listPending(offset: Int, limit: Int): EitherT[F, RepositoryError, (List[ProjectUpdateProposal], Long)]
  def updateStatus(
    id: ProposalId,
    status: ProposalStatus,
    moderatorId: UserId,
    comment: Option[String],
    reviewedAt: Instant
  ): EitherT[F, RepositoryError, Unit]
  def deletePending(projectId: ProjectId): EitherT[F, RepositoryError, Boolean]
