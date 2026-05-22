package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.core.domain.user.UserId

import java.time.Instant

trait Project:
  def id: ProjectId
  def ownerId: UserId
  def partner: ProjectPartnerId
  def status: ProjectStatus
  def checkpoints: ProjectCheckpoints
  def roles: Set[ProjectRole]
  def meta: ProjectMeta
  def prdMeta: ProjectPrdMeta
  def createdAt: Instant
  def editedAt: Option[Instant]
  def approvedAt: Option[Instant]

case class StudyProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: StudyPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends Project

case class CaseProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: CasePrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends Project

case class RealProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: ProjectCheckpoints,
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: RealPrdMeta,
  createdAt: Instant,
  editedAt: Option[Instant],
  approvedAt: Option[Instant]
) extends Project
