package ru.tpu.project.core.service.project

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.{CasePrdMeta, CaseProject, Project, ProjectId, ProjectMeta, ProjectStatus, RealPrdMeta, RealProject, StudyPrdMeta, StudyProject}
import ru.tpu.project.core.domain.user.UserId
import sttp.tapir.Schema
sealed trait ProjectResponse:
  def id: ProjectId
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def status: ProjectStatus
  def meta: ProjectMeta

object ProjectResponse:
  case class StudyProjectResponse(
                                   id: ProjectId,
                                   ownerId: UserId,
                                   partnerId: ProjectPartnerId,
                                   status: ProjectStatus,
                                   meta: ProjectMeta,
                                   prdMeta: StudyPrdMeta
                                 ) extends ProjectResponse
  case class CaseProjectResponse(
                                  id: ProjectId,
                                  ownerId: UserId,
                                  partnerId: ProjectPartnerId,
                                  status: ProjectStatus,
                                  meta: ProjectMeta,
                                  prdMeta: CasePrdMeta
                                ) extends ProjectResponse
  case class RealProjectResponse (
                                   id: ProjectId,
                                   ownerId: UserId,
                                   partnerId: ProjectPartnerId,
                                   status: ProjectStatus,
                                   meta: ProjectMeta,
                                   prdMeta: RealPrdMeta
                                 ) extends ProjectResponse
  given Encoder[StudyProjectResponse] = deriveEncoder
  given Decoder[StudyProjectResponse] = deriveDecoder

  given Encoder[CaseProjectResponse] = deriveEncoder
  given Decoder[CaseProjectResponse] = deriveDecoder

  given Encoder[RealProjectResponse] = deriveEncoder
  given Decoder[RealProjectResponse] = deriveDecoder

  given Encoder[ProjectResponse] = Encoder.instance:
    case s: StudyProjectResponse => summon[Encoder[StudyProjectResponse]].apply(s)
    case c: CaseProjectResponse =>  summon[Encoder[CaseProjectResponse]].apply(c)
    case r: RealProjectResponse =>  summon[Encoder[RealProjectResponse]].apply(r)

  def fromProject(p: Project): ProjectResponse = p match
    case s: StudyProject => StudyProjectResponse(s.id, s.ownerId, s.partner, s.status, s.meta, s.prdMeta)
    case c: CaseProject => CaseProjectResponse(c.id, c.ownerId, c.partner, c.status, c.meta, c.prdMeta)
    case r: RealProject => RealProjectResponse(r.id, r.ownerId, r.partner, r.status, r.meta, r.prdMeta)

  given Decoder[ProjectResponse] =
    summon[Decoder[StudyProjectResponse]].map(identity[ProjectResponse])
      .or(summon[Decoder[CaseProjectResponse]].map(identity[ProjectResponse]))
      .or(summon[Decoder[RealProjectResponse]].map(identity[ProjectResponse]))

  given Schema[ProjectResponse] = Schema.derived

