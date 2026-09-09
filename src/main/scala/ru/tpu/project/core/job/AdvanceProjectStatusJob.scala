package ru.tpu.project.core.job

import cats.data.EitherT
import cats.effect.{Async, Clock}
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.project.ProjectStatus

object AdvanceProjectStatusJob:
  def run[F[_]: Async](projectRepo: ProjectRepository[F])(
    using logger: Logger[F]
  ): F[Unit] =
    val job = for {
      ids <- projectRepo.findAllIds().leftWiden[AppError]
      _ <- ids.traverse_ { id =>
        for {
          maybeProject <- projectRepo.find(id).leftWiden[AppError]
          _ <- maybeProject match
            case Some(project) =>
              for {
                nowInstant  <- EitherT.liftF(Clock[F].realTimeInstant)
                now          = nowInstant.atZone(java.time.ZoneOffset.UTC).toLocalDate
                checkpoints  = project.checkpoints.checkpoints
                idxOpt       = checkpoints.zipWithIndex.collectFirst:
                  case (chk, i) if !chk.deadline.isAfter(now) => i
                _ <- idxOpt match
                  case Some(0) if project.status == ProjectStatus.Recruiting =>
                    projectRepo.updateStatus(id, ProjectStatus.RecruitmentCompleted, None).leftWiden[AppError]
                  case Some(1) if project.status == ProjectStatus.RecruitmentCompleted =>
                    projectRepo.updateStatus(id, ProjectStatus.InProgress, None).leftWiden[AppError]
                  case Some(i) if i == checkpoints.size - 1 && project.status == ProjectStatus.InProgress =>
                    projectRepo.updateStatus(id, ProjectStatus.Completed, None).leftWiden[AppError]
                  case _ => EitherT.rightT[F, AppError](())
              } yield ()
            case None => EitherT.liftF(logger.warn(s"No project found with id $id"))
        } yield ()
      }
    } yield ()

    job.value.flatMap:
      case Right(_)  => Async[F].unit
      case Left(err) => logger.error(s"AdvanceProjectStatusJob failed: ${err.code} ${err.msg}")
