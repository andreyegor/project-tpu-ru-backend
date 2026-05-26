package ru.tpu.project.core.service.project

import cats.syntax.all.*
import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.derivation.ConfiguredDecoder
import io.circe.derivation.ConfiguredEncoder
import io.scalaland.chimney.dsl.*
import sttp.tapir.Schema
import sttp.tapir.generic.auto.*

import java.time.Instant
import ru.tpu.project.core.algebra.repository.project.*
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.tag.ProjectTagId
import ru.tpu.project.core.domain.user.UserId

given Configuration = Configuration.default.withDiscriminator("type")

sealed trait CreateProjectRequest derives ConfiguredDecoder, ConfiguredEncoder:
  def ownerId: UserId
  def partnerId: ProjectPartnerId
  def meta: ProjectMeta
  def roles: Set[CreateProjectRolePayload]
  def checkpoints: ProjectCheckpointId
  def tagIds: Set[ProjectTagId]

  def toCreateProjectPayload(using now: Instant): Either[AppError, CreateProjectPayload] =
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
      toCreateSpecificProjectPayload(validRoles)
    }

  protected def toCreateSpecificProjectPayload(validRoles: Set[ProjectRole])(using now: Instant): CreateProjectPayload

object CreateProjectRequest:
  given Configuration = Configuration.default.withDiscriminator("type")

  case class CreateStudyProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoints: ProjectCheckpointId,
    prdMeta: StudyPrdMeta,
    tagIds: Set[ProjectTagId]

  ) extends CreateProjectRequest:

    override protected def toCreateSpecificProjectPayload(validRoles: Set[ProjectRole])(using now: Instant) =
      this.into[CreateStudyProjectPayload]
        .withFieldRenamed(_.tagIds, _.tags)
        .withFieldConst(_.id, ProjectId.random)
        .withFieldConst(_.status, ProjectStatus.Pending)
        .withFieldConst(_.roles, validRoles)
        .withFieldConst(_.createdAt, now)
        .withFieldConst(_.editedAt, None)
        .withFieldConst(_.approvedAt, None)
        .transform

  case class CreateCaseProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoints: ProjectCheckpointId,
    prdMeta: CasePrdMeta,
    tagIds: Set[ProjectTagId]
  ) extends CreateProjectRequest:

    override protected def toCreateSpecificProjectPayload(validRoles: Set[ProjectRole])(using now: Instant) =
      this.into[CreateCaseProjectPayload]
        .withFieldRenamed(_.tagIds, _.tags)
        .withFieldConst(_.id, ProjectId.random)
        .withFieldConst(_.status, ProjectStatus.Pending)
        .withFieldConst(_.roles, validRoles)
        .withFieldConst(_.createdAt, now)
        .withFieldConst(_.editedAt, None)
        .withFieldConst(_.approvedAt, None)
        .transform

  case class CreateRealProjectRequest(
    ownerId: UserId,
    partnerId: ProjectPartnerId,
    meta: ProjectMeta,
    roles: Set[CreateProjectRolePayload],
    checkpoints: ProjectCheckpointId,
    prdMeta: RealPrdMeta,
    tagIds: Set[ProjectTagId]
  ) extends CreateProjectRequest:

    override protected def toCreateSpecificProjectPayload(validRoles: Set[ProjectRole])(using now: Instant) =
      this.into[CreateRealProjectPayload]
        .withFieldRenamed(_.tagIds, _.tags)
        .withFieldConst(_.id, ProjectId.random)
        .withFieldConst(_.status, ProjectStatus.Pending)
        .withFieldConst(_.roles, validRoles)
        .withFieldConst(_.createdAt, now)
        .withFieldConst(_.editedAt, None)
        .withFieldConst(_.approvedAt, None)
        .transform

  given Schema[CreateProjectRequest] = Schema.derived[CreateProjectRequest]
