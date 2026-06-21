package ru.tpu.project.core.domain.project

import java.time.Instant

import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.tag.ProjectTag
import ru.tpu.project.core.domain.user.UserId

trait Project:
  def id: ProjectId
  def ownerId: UserId
  def partner: ProjectPartnerId
  def status: ProjectStatus
  def checkpoints: ProjectCheckpoints
  def roles: Set[ProjectRole]
  def primaryTag: ProjectTag
  def tags: Set[ProjectTag]
  def meta: ProjectMeta
  def prdMeta: ProjectPrdMeta
  def createdAt: Instant
  def editedAt: Option[Instant]
  def approvedAt: Option[Instant]
  def isPromoted: Boolean

case class StudyProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  primaryTag: ProjectTag,
  tags: Set[ProjectTag],
  meta: ProjectMeta,
  prdMeta: StudyPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant],
  isPromoted: Boolean = false
) extends Project

case class CaseProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  primaryTag: ProjectTag,
  tags: Set[ProjectTag],
  meta: ProjectMeta,
  prdMeta: CasePrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant],
  isPromoted: Boolean = false
) extends Project

case class RealProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  primaryTag: ProjectTag,
  tags: Set[ProjectTag],
  meta: ProjectMeta,
  prdMeta: RealPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant],
  isPromoted: Boolean = false
) extends Project
