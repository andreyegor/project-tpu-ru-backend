package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import doobie.*
import doobie.implicits.*
import io.circe.syntax.*
import io.circe.Json
import doobie.postgres.circe.jsonb.implicits.*
import doobie.postgres.implicits.*


import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.user.UserId

import java.time.Instant

object ProjectDoobie:
    def impl[F[_] : Async](xa: Transactor[F]): ProjectRepository[F] =
      val runDoobie = RunDoobie.impl[F](xa)

      new ProjectRepository[F]:

        override def create(p: Project): EitherT[F, RepositoryError, Project] =

          val (projectType, prdMetaJson, partnerIdUuid) = p match
            case s: StudyProject => ("study", s.prdMeta.asJson, s.partner.value)
            case c: CaseProject => ("case", c.prdMeta.asJson, c.partner.value)
            case r: RealProject => ("real", r.prdMeta.asJson, r.partner.value)

          val query =
            sql"""
             INSERT INTO projects (
               project_id, project_type, owner_id, partner_id, status,
               meta, prd_meta, created_at, approved_at
             ) VALUES (
               ${p.id.value},
               $projectType,
               ${p.ownerId.value},
               $partnerIdUuid,
               ${p.status.toString},
               ${p.meta.asJson},
               $prdMetaJson,
               ${p.createdAt},
               ${p.approvedAt}
             )
           """.update.run

          runDoobie(query).map(_ => p)

        override def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]] = {

          val query = sql"""
    SELECT project_id, project_type, owner_id, partner_id, status,
           meta, prd_meta, created_at, approved_at
    FROM projects
    WHERE project_id = ${id.value}
  """.query[(
              String,          // project_id
                String,          // project_type
                Int,             // owner_id
                java.util.UUID,  // partner_id
                String,          // status
                Json,            // meta
                Json,            // prd_meta
                Instant,         // created_at
                Option[Instant]  // approved_at
              )]
            .map { case (pId, pType, oId, partId, statusStr, metaJson, prdMetaJson, createdAt, approvedAt) =>

              val projectId = ProjectId.unsafe(pId)
              val ownerId = UserId(oId)
              val partnerId = ProjectPartnerId(partId, None)

              val status = ProjectStatus.valueOf(statusStr)

              val meta = metaJson.as[ProjectMeta].fold(throw _, identity)

              // Полиморфная сборка ...... ...
              pType.toLowerCase match
                case "study" =>
                  val prdMeta = prdMetaJson.as[StudyPrdMeta].fold(throw _, identity)
                  StudyProject(projectId, ownerId, partnerId, status, Set.empty, Set.empty, meta, prdMeta, createdAt, approvedAt)

                case "case" =>
                  val prdMeta = prdMetaJson.as[CasePrdMeta].fold(throw _, identity)
                  CaseProject(projectId, ownerId, partnerId, status, Set.empty, Set.empty, meta, prdMeta, createdAt, approvedAt)

                case "real" =>
                  val prdMeta = prdMetaJson.as[RealPrdMeta].fold(throw _, identity)
                  RealProject(projectId, ownerId, partnerId, status, Set.empty, Set.empty, meta, prdMeta, createdAt, approvedAt)

                case _ =>
                  // Наверное так?
                  throw new RuntimeException(s"Unknown project type in database: $pType")
            }
            .option

          runDoobie(query)
        }