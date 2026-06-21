package ru.tpu.project.core.algebra.repository.project

import java.time.Instant

import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.tag.ProjectTagId
import ru.tpu.project.core.domain.user.UserId

trait CreateProjectPayload:
  def id: ProjectId
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def status: ProjectStatus
  def checkpoints: ProjectCheckpointId
  def roles: Set[ProjectRole]
  def primaryTagId: ProjectTagId
  def tags: Set[ProjectTagId]
  def meta: ProjectMeta
  def prdMeta: ProjectPrdMeta
  def createdAt: Instant
  def editedAt: Option[Instant]
  def approvedAt: Option[Instant]

case class CreateStudyProjectPayload(
  id: ProjectId,
  ownerId: UserId,
  partnerId: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpointId,
  roles: Set[ProjectRole],
  primaryTagId: ProjectTagId,
  tags: Set[ProjectTagId],
  meta: ProjectMeta,
  prdMeta: StudyPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends CreateProjectPayload

case class CreateCaseProjectPayload(
  id: ProjectId,
  ownerId: UserId,
  partnerId: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpointId,
  roles: Set[ProjectRole],
  primaryTagId: ProjectTagId,
  tags: Set[ProjectTagId],
  meta: ProjectMeta,
  prdMeta: CasePrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends CreateProjectPayload

case class CreateRealProjectPayload(
  id: ProjectId,
  ownerId: UserId,
  partnerId: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpointId,
  roles: Set[ProjectRole],
  primaryTagId: ProjectTagId,
  tags: Set[ProjectTagId],
  meta: ProjectMeta,
  prdMeta: RealPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends CreateProjectPayload
