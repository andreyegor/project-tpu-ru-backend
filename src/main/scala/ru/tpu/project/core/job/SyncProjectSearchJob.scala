package ru.tpu.project.core.job

import cats.effect.Async
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import ru.tpu.project.core.algebra.client.search.ProjectSearchClient
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.AppError

object SyncProjectSearchJob:
  private val BatchSize = 100

  def run[F[_]: Async](
    projectRepo: ProjectRepository[F],
    searchClient: ProjectSearchClient[F]
  )(using logger: Logger[F]
  ): F[Unit] =
    val sync = for {
      dbIds     <- projectRepo.findAllIds().leftWiden[AppError]
      searchIds <- searchClient.getAllIds.leftWiden[AppError]
      dbIdSet    = dbIds.toSet
      orphanIds  = searchIds.filterNot(dbIdSet.contains)

      _ <- dbIds.grouped(BatchSize).toList.traverse_ { batch =>
        for {
          projects <- projectRepo.findMany(batch).leftWiden[AppError]
          _        <- searchClient.indexMany(projects).leftWiden[AppError]
        } yield ()
      }

      _ <- orphanIds.traverse_(id => searchClient.delete(id).leftWiden[AppError])
    } yield (dbIds.size, orphanIds.size)

    sync.value.flatMap:
      case Right((indexed, removed)) =>
        logger.info(s"SyncProjectSearchJob: indexed $indexed projects, removed $removed orphans")
      case Left(error) =>
        logger.error(s"SyncProjectSearchJob failed: ${error.code} ${error.msg}")
