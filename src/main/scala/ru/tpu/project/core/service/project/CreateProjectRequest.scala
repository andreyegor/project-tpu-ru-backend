package ru.tpu.project.core.service.project

import io.circe.{Decoder, Encoder}
import io.circe.derivation.{Configuration, ConfiguredDecoder}
import io.circe.generic.auto.*
import cats.syntax.all.*
import sttp.tapir.generic.auto._
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.{CasePrdMeta, CaseProject, Project, ProjectCheckpoint, ProjectId, ProjectMeta, ProjectStatus, RealPrdMeta, RealProject, StudyPrdMeta, StudyProject}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import sttp.tapir.Schema

import java.time.Instant

sealed trait CreateProjectRequest:
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def meta: ProjectMeta
  def roles: Set[CreateProjectRolePayload]
  def checkpoint: String

  def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Either[AppError, Project]

object CreateProjectRequest:
  given Configuration = Configuration.default.withDiscriminator("type")

  case class StudyProjectRequest(
                                  ownerId: UserId,
                                  partnerId: ProjectPartnerId,
                                  meta: ProjectMeta,
                                  roles: Set[CreateProjectRolePayload],
                                  checkpoint: String,
                                  prdMeta: StudyPrdMeta
                                ) extends CreateProjectRequest derives ConfiguredDecoder:

    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Either[AppError, Project] =

      val domainCheckpoint = ProjectCheckpoint.unsafe(checkpoint)

      val domainRolesEither: Either[AppError, Set[ProjectRole]] = roles.toList.traverse { payload =>
        ProjectRole.create(
          roleId = ProjectRoleId.random,
          placesCount = payload.placesCount,
          minPlacesCount = payload.minPlacesCount,
          places = Set.empty, // Изначально на проекте никого нет
          meta = payload.meta
        )
      }.map(_.toSet)

      domainRolesEither.map { validRoles =>
        StudyProject(
          id = projectId,
          ownerId = ownerId,
          partner = partnerId,
          status = status,
          checkpoint = domainCheckpoint,
          roles = validRoles,
          meta = meta,
          prdMeta = prdMeta,
          createdAt = now,
          editedAt = Option.apply(now),
          approvedAt = None,
        )
      }

  case class CaseProjectRequest(
                                 ownerId: UserId,
                                 partnerId: ProjectPartnerId,
                                 meta: ProjectMeta,
                                 roles: Set[CreateProjectRolePayload],
                                 checkpoint: String,
                                 prdMeta: CasePrdMeta
                               ) extends CreateProjectRequest derives ConfiguredDecoder:

    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Either[AppError, Project] =

      val domainCheckpoint = ProjectCheckpoint.unsafe(checkpoint)

      val domainRolesEither: Either[AppError, Set[ProjectRole]] = roles.toList.traverse { payload =>
        ProjectRole.create(
          roleId = ProjectRoleId.random,
          placesCount = payload.placesCount,
          minPlacesCount = payload.minPlacesCount,
          places = Set.empty, // Изначально на проекте никого нет
          meta = payload.meta
        )
      }.map(_.toSet)

      domainRolesEither.map { validRoles =>
        CaseProject(
          id = projectId,
          ownerId = ownerId,
          partner = partnerId,
          status = status,
          checkpoint = domainCheckpoint,
          roles = validRoles,
          meta = meta,
          prdMeta = prdMeta,
          createdAt = now,
          editedAt = Option.apply(now),
          approvedAt = None
        )
      }

  case class RealProjectRequest(
                                 ownerId: UserId,
                                 partnerId: ProjectPartnerId,
                                 now: Instant,
                                 meta: ProjectMeta,
                                 roles: Set[CreateProjectRolePayload],
                                 checkpoint: String,
                                 prdMeta: RealPrdMeta

                               ) extends CreateProjectRequest derives ConfiguredDecoder:
    override def toProject(projectId: ProjectId, status: ProjectStatus, now: Instant): Either[AppError, Project] =

      val domainCheckpoint = ProjectCheckpoint.unsafe(checkpoint)

      val domainRolesEither: Either[AppError, Set[ProjectRole]] = roles.toList.traverse { payload =>
        ProjectRole.create(
          roleId = ProjectRoleId.random,
          placesCount = payload.placesCount,
          minPlacesCount = payload.minPlacesCount,
          places = Set.empty, // Изначально на проекте никого нет
          meta = payload.meta
        )
      }.map(_.toSet)

      domainRolesEither.map { validRoles =>
        RealProject(
          id = projectId,
          ownerId = ownerId,
          partner = partnerId,
          status = status,
          checkpoint = domainCheckpoint,
          roles = validRoles,
          meta = meta,
          prdMeta = prdMeta,
          createdAt = now,
          editedAt = Option.apply(now),
          approvedAt = None
        )
      }

  given Decoder[CreateProjectRequest] =
  summon[Decoder[StudyProjectRequest]].map(identity[CreateProjectRequest])
    .or(summon[Decoder[CaseProjectRequest]].map(identity[CreateProjectRequest]))
    .or(summon[Decoder[RealProjectRequest]].map(identity[CreateProjectRequest]))

  given Encoder[CreateProjectRequest] = Encoder.instance:
    case s: StudyProjectRequest => summon[Encoder[StudyProjectRequest]].apply(s)
    case c: CaseProjectRequest => summon[Encoder[CaseProjectRequest]].apply(c)
    case r: RealProjectRequest => summon[Encoder[RealProjectRequest]].apply(r)

  given Schema[CreateProjectRequest] = Schema.derived[CreateProjectRequest]


