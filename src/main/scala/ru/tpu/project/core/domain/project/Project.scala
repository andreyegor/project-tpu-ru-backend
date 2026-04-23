package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project._
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.user.UserId

import java.time.Instant

trait Project:
  def id: ProjectId
  def ownerId: UserId
  def partner: ProjectPartnerId | UserId
  def status: ProjectStatus
  def checkpoints: Set[ProjectCheckpoint]
  def roles: Set[ProjectRole]
  def meta: ProjectMeta
  def prdMeta: ProjectPrdMeta
  def createdAt: Instant
  def approvedAt: Option[Instant]

case class StudyProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: Set[ProjectCheckpoint],
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: StudyPrdMeta,
  createdAt: Instant,
  approvedAt: Option[Instant]
) extends Project

case class CaseProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: Set[ProjectCheckpoint],
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: CasePrdMeta,
  createdAt: Instant,
  approvedAt: Option[Instant]
) extends Project

case class RealProject(
  id: ProjectId,
  ownerId: UserId,
  partner: ProjectPartnerId,
  status: ProjectStatus,
  checkpoints: Set[ProjectCheckpoint],
  roles: Set[ProjectRole],
  meta: ProjectMeta,
  prdMeta: RealPrdMeta,
  createdAt: Instant,
  approvedAt: Option[Instant]
) extends Project
