package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.effect.Clock
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait ProjectService[F[_]]:
  def createProject(managerId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectResponse]
  def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse]

object ProjectService:
  def impl[F[_]: Sync](
    projectRepo: ProjectRepository[F],
    userRepo: UserRepository[F]
  ): ProjectService[F] =
    new ProjectService[F]:
      override def createProject(userId: UserId, req: CreateProjectRequest): EitherT[F, AppError, ProjectResponse] =
        for {
          caps <- userRepo.findCapabilities(userId).leftWiden[AppError]
          _ <- EitherT.cond[F](
            caps.contains(UserCapability.CanCreateProjects),
            (),
            ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to create projects"): AppError
          )

          now <- EitherT.liftF(Clock[F].realTimeInstant)

          newId = ProjectId.random

          newProject <- EitherT.fromEither[F](req.toProject(newId, ProjectStatus.Pending, now))

          saved <- projectRepo.create(newProject).leftWiden[AppError]
        } yield ProjectResponse.fromProject(saved)

      override def getProject(projectId: ProjectId): EitherT[F, AppError, ProjectResponse] =
        for {
          projectOpt <- projectRepo.find(projectId).leftWiden[AppError]
          project <- EitherT.fromOption[F](
            projectOpt,
            RepositoryError.NotFound("PROJECT_NOT_FOUND", "Project not found"): AppError
          )
        } yield ProjectResponse.fromProject(project)
