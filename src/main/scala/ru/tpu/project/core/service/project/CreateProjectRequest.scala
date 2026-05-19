package ru.tpu.project.core.service.project

import cats.syntax.all.*
import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.derivation.ConfiguredDecoder
import io.circe.derivation.ConfiguredEncoder
import sttp.tapir.Schema
import sttp.tapir.generic.auto.*

import java.time.Instant

import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.CasePrdMeta
import ru.tpu.project.core.domain.project.CaseProject
import ru.tpu.project.core.domain.project.Project
import ru.tpu.project.core.domain.project.ProjectCheckpoint
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectMeta
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.RealPrdMeta
import ru.tpu.project.core.domain.project.RealProject
import ru.tpu.project.core.domain.project.StudyPrdMeta
import ru.tpu.project.core.domain.project.StudyProject
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.user.UserId

given Configuration = Configuration.default.withDiscriminator("type")

sealed trait CreateProjectRequest derives ConfiguredDecoder, ConfiguredEncoder:
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def meta: ProjectMeta
  def roles: Set[CreateProjectRolePayload]
  def checkpoint: String

  def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Either[AppError, Project] =
    val domainCheckpoint = ProjectCheckpoint.unsafe(checkpoint)

    val domainRolesEither: Either[AppError, Set[ProjectRole]] = roles.toList.traverse { payload =>
      ProjectRole.create(
        roleId = ProjectRoleId.random,
        placesCount = payload.placesCount,
        minPlacesCount = payload.minPlacesCount,
        places = Set.empty,
        skills = payload.skills,
        meta = payload.meta
      )
    }.map(_.toSet)

    domainRolesEither.map { validRoles =>
      buildSpecificProject(projectId, status, domainCheckpoint, validRoles, now)
    }

  protected def buildSpecificProject(
    id: ProjectId,
    status: ProjectStatus,
    domainCheckpoint: ProjectCheckpoint,
    validRoles: Set[ProjectRole],
    now: Instant
  ): Project

object CreateProjectRequest:
  given Configuration = Configuration.default.withDiscriminator("type")

  case class StudyProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoint: String,
    prdMeta: StudyPrdMeta
  ) extends CreateProjectRequest:

    override protected def buildSpecificProject(id: ProjectId, status: ProjectStatus, checkpoint: ProjectCheckpoint, rls: Set[ProjectRole], now: Instant): Project =
      StudyProject(
        id = id, ownerId = ownerId, partner = partnerId, status = status,
        checkpoint = checkpoint, roles = rls, meta = meta, prdMeta = prdMeta,
        createdAt = now, editedAt = Some(now), approvedAt = None
      )

  case class CaseProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoint: String,
    prdMeta: CasePrdMeta
  ) extends CreateProjectRequest:

    override protected def buildSpecificProject(id: ProjectId, status: ProjectStatus, checkpoint: ProjectCheckpoint, rls: Set[ProjectRole], now: Instant): Project =
      CaseProject(
        id = id, ownerId = ownerId, partner = partnerId, status = status,
        checkpoint = checkpoint, roles = rls, meta = meta, prdMeta = prdMeta,
        createdAt = now, editedAt = Some(now), approvedAt = None
      )

  case class RealProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoint: String,
    prdMeta: RealPrdMeta
  ) extends CreateProjectRequest:

    override protected def buildSpecificProject(id: ProjectId, status: ProjectStatus, checkpoint: ProjectCheckpoint, rls: Set[ProjectRole], now: Instant): Project =
      RealProject(
        id = id, ownerId = ownerId, partner = partnerId, status = status,
        checkpoint = checkpoint, roles = rls, meta = meta, prdMeta = prdMeta,
        createdAt = now, editedAt = Some(now), approvedAt = None
      )

  given Schema[CreateProjectRequest] = Schema.derived[CreateProjectRequest]
