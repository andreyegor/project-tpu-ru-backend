package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import doobie.*
import doobie.Transactor
import doobie.implicits.*

import ru.tpu.project.core.algebra.repository.tag.FindAllTagsResult
import ru.tpu.project.core.algebra.repository.tag.TagRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.tag.ProjectTag
import ru.tpu.project.core.domain.project.tag.ProjectTagId

object TagDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): TagRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)

    new TagRepository[F]:
      override def findAll(query: String, offset: Int, limit: Int): EitherT[F, RepositoryError, FindAllTagsResult] =
        val searchPattern = s"%$query%"

        val transaction: ConnectionIO[FindAllTagsResult] = for {
          total <- sql"""
      SELECT COUNT(*)
      FROM tags
      WHERE tag_name ILIKE $searchPattern
    """.query[Long].unique

          tags <- sql"""
      SELECT tag_id, tag_name
      FROM tags
      WHERE tag_name ILIKE $searchPattern
      ORDER BY tag_name
      LIMIT $limit OFFSET $offset
    """.query[(String, String)]
            .map { case (id, name) => ProjectTag(ProjectTagId.unsafe(id), SafeString.trust(name)) }
            .to[List]

        } yield FindAllTagsResult(tags, total, offset, limit)

        runDoobie(transaction)

      override def findById(id: ProjectTagId): EitherT[F, RepositoryError, Option[ProjectTag]] =
        runDoobie(
          sql"""
                SELECT tag_id, tag_name
                FROM tags
                WHERE tag_id = ${id.value}
                LIMIT 1
            """.query[(String, String)]
            .map { case (tagId, name) => ProjectTag(ProjectTagId.unsafe(tagId), SafeString.trust(name)) }
            .option
        )

      override def create(tag: ProjectTag): EitherT[F, RepositoryError, Int] = runDoobie(
        sql"""
             INSERT INTO tags (tag_id, tag_name)
             VALUES (${tag.tagId.value}, ${tag.tagName.value})
             """.update.run
      )

      override def update(tag: ProjectTag): EitherT[F, RepositoryError, Int] =
        runDoobie(
          sql"""
                UPDATE tags
                SET tag_name = ${tag.tagName.value}
                WHERE tag_Id = ${tag.tagId.value}
               """.update.run
        )

      override def delete(id: ProjectTagId): EitherT[F, RepositoryError, Int] =
        runDoobie(
          sql"""
            DELETE FROM tags
            WHERE tag_id = ${id.value}
            """.update.run
        )
