package ru.tpu.project.core.job

import cats.data.EitherT
import cats.effect.Async
import cats.effect.Clock
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import cats.data.NonEmptyList

import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.project.ProjectStatus

object AdvanceProjectStatusJob:
  def run[F[_]: Async](
    projectRepo: ProjectRepository[F]
  )(using logger: Logger[F]
  ): F[Unit] =
    val job = for {
      snapshots <- projectRepo.findAllStatusSnapshots(NonEmptyList.of(
                     ProjectStatus.Recruiting,
                     ProjectStatus.RecruitmentCompleted,
                     ProjectStatus.InProgress
                   )).leftWiden[AppError]
      nowInstant <- EitherT.liftF(Clock[F].realTimeInstant)
      now = nowInstant.atZone(java.time.ZoneOffset.UTC).toLocalDate
      _ <- EitherT.liftF(snapshots.traverse_ { snapshot =>
        val checkpoints = snapshot.checkpoints
        val idxOpt = checkpoints.zipWithIndex.findLast { case (chk, _) => !chk.deadline.isAfter(now) }.map(_._2)
        val update = idxOpt match
          case Some(0) if snapshot.status == ProjectStatus.Recruiting =>
            projectRepo.updateStatus(snapshot.id, ProjectStatus.RecruitmentCompleted, None).leftWiden[AppError]
          case Some(1) if snapshot.status == ProjectStatus.RecruitmentCompleted =>
            projectRepo.updateStatus(snapshot.id, ProjectStatus.InProgress, None).leftWiden[AppError]
          case Some(i) if i == checkpoints.size - 1 && snapshot.status == ProjectStatus.InProgress =>
            projectRepo.updateStatus(snapshot.id, ProjectStatus.Completed, None).leftWiden[AppError]
          case _ => EitherT.rightT[F, AppError](())
        update.value.flatMap:
          case Right(_) => Async[F].unit
          case Left(err) => logger.error(s"Failed to advance status for project ${snapshot.id.value}: ${err.code} ${err.msg}")
      })
    } yield ()

    job.value.flatMap:
      case Right(_) => Async[F].unit
      case Left(err) => logger.error(s"AdvanceProjectStatusJob failed: ${err.code} ${err.msg}")
