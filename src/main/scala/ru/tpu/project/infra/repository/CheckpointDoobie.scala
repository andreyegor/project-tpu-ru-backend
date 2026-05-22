package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all.*
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*

import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.checkpoint.CheckpointRepository
import ru.tpu.project.core.algebra.repository.checkpoint.FindAllCheckpointsResult
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.infra.repository.RunDoobie

object CheckpointDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): CheckpointRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)

    new CheckpointRepository[F]:

      override def create(name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, RepositoryError, ProjectCheckpointId] =
        val checkpointId = ProjectCheckpointId.random

        val transaction: ConnectionIO[Unit] = for {
          _ <- sql"INSERT INTO checkpoints (checkpoints_id, name) VALUES (${checkpointId.value}, $name)".update.run
          _ <- checkpoints.traverse { checkpoint =>
            sql"""
                    INSERT INTO checkpoint_items (checkpoints_id, title, deadline)
                    VALUES (${checkpointId.value}, ${checkpoint.title.value}, ${checkpoint.deadline})
                  """.update.run
          }
        } yield ()

        runDoobie(transaction).map(_ => checkpointId)

      override def get(id: ProjectCheckpointId): EitherT[F, RepositoryError, Option[ProjectCheckpoints]] =
        val query: ConnectionIO[Option[ProjectCheckpoints]] = for {
          rows <- sql"""
                    SELECT c.name, ci.title, ci.deadline
                    FROM checkpoints c
                    LEFT JOIN checkpoint_items ci ON c.checkpoints_id = ci.checkpoints_id
                    WHERE c.checkpoints_id = ${id.value}
                    ORDER BY ci.deadline ASC
                  """.query[(String, Option[String], Option[LocalDate])].to[List]

          result = if (rows.isEmpty) None
          else
            val name = rows.head._1
            val items = rows.collect { case (_, Some(title), Some(deadline)) =>
              ProjectCheckpoint(SafeString.trust(title), deadline)
            }
            Some(ProjectCheckpoints(id, SafeString.trust(name), items))
        } yield result

        runDoobie(query)

      override def findAll(offset: Int, limit: Int): EitherT[F, RepositoryError, FindAllCheckpointsResult] =
        val query: ConnectionIO[FindAllCheckpointsResult] = for {
          total <- sql"SELECT COUNT(*) FROM checkpoints".query[Long].unique

          rows <- sql"""
                    SELECT c.checkpoints_id, c.name, ci.title, ci.deadline
                    FROM (
                      SELECT checkpoints_id, name FROM checkpoints
                      ORDER BY checkpoints_id
                      LIMIT $limit OFFSET $offset
                    ) c
                    LEFT JOIN checkpoint_items ci ON c.checkpoints_id = ci.checkpoints_id
                    ORDER BY c.checkpoints_id, ci.deadline ASC
                  """.query[(String, String, Option[String], Option[LocalDate])].to[List]

          checkpoints = rows
            .groupBy(_._1)
            .toList
            .sortBy(_._1)
            .map { case (checkpointsId, items) =>
              val id = ProjectCheckpointId.unsafe(checkpointsId)
              val name = items.head._2
              val checkpointsList = items.collect { case (_, _, Some(title), Some(deadline)) =>
                ProjectCheckpoint(SafeString.trust(title), deadline)
              }
              ProjectCheckpoints(id, SafeString.trust(name), checkpointsList)
            }
        } yield FindAllCheckpointsResult(checkpoints, total, offset, limit)

        runDoobie(query)

      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[F, RepositoryError, Int] =
        val transaction: ConnectionIO[Int] = for {
          _ <- sql"UPDATE checkpoints SET name = $name WHERE checkpoints_id = ${id.value}".update.run
          _ <- sql"DELETE FROM checkpoint_items WHERE checkpoints_id = ${id.value}".update.run
          _ <- checkpoints.traverse { checkpoint =>
            sql"""
                    INSERT INTO checkpoint_items (checkpoints_id, title, deadline)
                    VALUES (${id.value}, ${checkpoint.title.value}, ${checkpoint.deadline})
                  """.update.run
          }
        } yield 1

        runDoobie(transaction)

      override def delete(id: ProjectCheckpointId): EitherT[F, RepositoryError, Int] =
        runDoobie(sql"DELETE FROM checkpoints WHERE checkpoints_id = ${id.value}".update.run)
