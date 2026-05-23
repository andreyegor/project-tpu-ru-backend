package ru.tpu.project.core.algebra.repository.project

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.role.{ProjectRole, ProjectRoleId}
import ru.tpu.project.core.domain.project.usecase.dto.{DtoProjectUpdate, RoleUpdateData}
import ru.tpu.project.core.domain.project.{Project, ProjectId}

trait ProjectRepository[F[_]]:
  def create(project: CreateProjectPayload): EitherT[F, RepositoryError, Unit]

  def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]]

  def delete(id: ProjectId): EitherT[F, RepositoryError, Unit]

  def getRolesByProjectId(id: ProjectId): EitherT[F, RepositoryError, List[ProjectRole]]
  def updateProjectAggregated(
    projectId: ProjectId,
    detailsUpdate: DtoProjectUpdate,
    rolesToInsert: List[RoleUpdateData],
    rolesToUpdate: List[(ProjectRoleId, RoleUpdateData)],
    roleIdsToDelete: Set[ProjectRoleId]
  ): EitherT[F, RepositoryError, Unit]