package ru.tpu.project.core.service.project

import io.circe.{Decoder, Encoder}
import io.circe.derivation.{Configuration, ConfiguredDecoder}
import io.circe.generic.auto.*
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.{CasePrdMeta, CaseProject, Project, ProjectId, ProjectMeta, ProjectStatus, RealPrdMeta, RealProject, StudyPrdMeta, StudyProject}
import ru.tpu.project.core.domain.user.UserId
import sttp.tapir.Schema

import java.time.Instant

sealed trait CreateProjectRequest:
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def meta: ProjectMeta

  def toProject(
                 projectId: ProjectId,
                 status: ProjectStatus,
                 now: Instant
               ): Project

object CreateProjectRequest:
  given Configuration = Configuration.default.withDiscriminator("type")

  case class StudyProjectRequest(
                                  ownerId: UserId,
                                  partnerId: ProjectPartnerId,
                                  meta: ProjectMeta,
                                  prdMeta: StudyPrdMeta
                                ) extends CreateProjectRequest derives ConfiguredDecoder:

    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Project =
      StudyProject(
        id = projectId,
        ownerId = ownerId,
        partner = partnerId,
        status = status,
        checkpoints = Set.empty,
        roles = Set.empty,
        meta = meta,
        prdMeta = prdMeta,
        createdAt = now,
        approvedAt = None
      )

  case class CaseProjectRequest(
                                 ownerId: UserId,
                                 partnerId: ProjectPartnerId,
                                 meta: ProjectMeta,
                                 prdMeta: CasePrdMeta
                               ) extends CreateProjectRequest derives ConfiguredDecoder:

    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Project =
      CaseProject(
        id = projectId,
        ownerId = ownerId,
        checkpoints = Set.empty,
        roles = Set.empty,
        meta = meta,
        prdMeta = prdMeta,
        createdAt = now,
        partner = partnerId,
        status = status,
        approvedAt = None
      )

  case class RealProjectRequest(
                                 ownerId: UserId,
                                 partnerId: ProjectPartnerId,
                                 now: Instant,
                                 meta: ProjectMeta,
                                 prdMeta: RealPrdMeta

                               ) extends CreateProjectRequest derives ConfiguredDecoder:
    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Project = RealProject(
        id = projectId,
        ownerId = ownerId,
        checkpoints = Set.empty,
        roles = Set.empty,
        meta = meta,
        prdMeta = prdMeta,
        createdAt = now,
        partner = partnerId,
        status = status,
        approvedAt = None
      )

  given Decoder[CreateProjectRequest] =
  summon[Decoder[StudyProjectRequest]].map(identity[CreateProjectRequest])
    .or(summon[Decoder[CaseProjectRequest]].map(identity[CreateProjectRequest]))
    .or(summon[Decoder[RealProjectRequest]].map(identity[CreateProjectRequest]))

  given Encoder[CreateProjectRequest] = Encoder.instance:
    case s: StudyProjectRequest => summon[Encoder[StudyProjectRequest]].apply(s)
    case c: CaseProjectRequest => summon[Encoder[CaseProjectRequest]].apply(c)
    case r: RealProjectRequest => summon[Encoder[RealProjectRequest]].apply(r)

  given Schema[CreateProjectRequest] = Schema.derived


