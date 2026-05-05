package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.implicits.toTraverseOps
import doobie.*
import doobie.implicits.*
import io.circe.Json
import doobie.postgres.circe.jsonb.implicits.*
import doobie.postgres.implicits.*
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.id.NanoId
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
          val (realPartnerId: Option[String], userPartnerId: Option[Int]) = p.partner match

            case partner: ProjectPartnerId =>
              (Some(partner.value.asInstanceOf[String]), None)
              // тут либо cannot be checked at runtime, либо match may not be exhaustive. (fail on pattern case UserId)
            case userId: UserId @unchecked =>
              (None, Some(userId.asInstanceOf[Int]))

          val (projectType, insertDetails) = p match
            case s: StudyProject =>
              val mvpArray = s.prdMeta.mvp.value.map(_.value)

              val query =
                sql"""
                        INSERT INTO study_project_details (project_id, title, description, problem, goal, mvp)
                        VALUES (
                          ${p.id.value}, ${p.meta.title.value}, ${p.meta.description.value},
                          ${s.prdMeta.problem.value}, ${s.prdMeta.goal.value}, $mvpArray
                        )
                      """.update.run

              ("Study", query)

            case c: CaseProject =>
              val reqArray = c.prdMeta.requirements.value.map(_.value)
              val mvpArray = c.prdMeta.mvp.value.map(_.value)

              val query =
                sql"""
                        INSERT INTO case_project_details (project_id, title, description, problem, context, audience, requirements, mvp)
                        VALUES (
                          ${p.id.value}, ${p.meta.title.value}, ${p.meta.description.value},
                          ${c.prdMeta.problem.value}, ${c.prdMeta.context.value}, ${c.prdMeta.audience.value},
                          $reqArray, $mvpArray
                        )
                      """.update.run

              ("Case", query)

            case r: RealProject =>
              val reqArray = r.prdMeta.requirements.value.map(_.value)
              val metricsArray = r.prdMeta.metrics.value.map(_.value)

              val query =
                sql"""
                        INSERT INTO real_project_details (project_id, title, description, product_vision, project_goal, business_goal, audience, requirements, metrics)
                        VALUES (
                          ${p.id.value}, ${p.meta.title.value}, ${p.meta.description.value},
                          ${r.prdMeta.productVision.value}, ${r.prdMeta.projectGoal.value}, ${r.prdMeta.businessGoal.value},
                          ${r.prdMeta.audience.value}, $reqArray, $metricsArray
                        )
                      """.update.run

              ("Real", query)

          val transaction: ConnectionIO[Unit] = for {

            _ <-
              sql"""
                      INSERT INTO projects (
                        project_id, type_id, owner_id, real_partner_id, user_partner_id,
                        status_id, checkpoint_id, created_at, edited_at, approved_at
                      ) VALUES (
                        ${p.id.value},
                        (SELECT type_id FROM project_types_catalog WHERE type_name = $projectType),
                        ${p.ownerId.value},
                        $realPartnerId,
                        $userPartnerId,
                        (SELECT status_id FROM project_statuses_catalog WHERE status_name = ${p.status.toString}),
                        ${p.checkpoint.value},
                        ${p.createdAt},
                        ${p.editedAt},
                        ${p.approvedAt}
                      )
                    """.update.run

            _ <- insertDetails

            _ <- p.roles.toList.traverse { role =>
              sql"""
                        INSERT INTO project_roles (
                          role_id, project_id, places_count, min_places_count, meta_name, meta_description
                        ) VALUES (
                          ${role.roleId}, ${p.id}, ${role.placesCount},
                          ${role.minPlacesCount}, ${role.meta.name.value}, ${role.meta.description.value}
                        )
                      """.update.run
            }

          } yield ()

          runDoobie(transaction).map(_ => p)

        override def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]] = {

          val query = sql"""
    SELECT project_id, project_type, owner_id, partner_id, status,
           meta, prd_meta, created_at, edited_at, approved_at
    FROM projects
    WHERE project_id = ${id.value}
  """.query[(
              String,          // project_id
                String,          // project_type
                Int,             // owner_id
                NanoId[16],  // partner_id
                String,          // status
                Json,            // meta
                Json,            // prd_meta
                Instant,         // created_at
                Option[Instant], // edited_at
                Option[Instant]  // approved_at
              )]
            .map { case (pId, pType, oId, partId, statusStr, metaJson, prdMetaJson, createdAt, edited_at, approvedAt) =>

              val projectId = ProjectId.unsafe(pId)
              val ownerId = UserId(oId)
              val partnerId = ProjectPartnerId(partId, None)

              val status = ProjectStatus.valueOf(statusStr)

              val meta = metaJson.as[ProjectMeta].fold(throw _, identity)

              // Полиморфная сборка ...... ...
              pType.toLowerCase match
                case "study" =>
                  val prdMeta = prdMetaJson.as[StudyPrdMeta].fold(throw _, identity)
                  StudyProject(projectId, ownerId, partnerId, status, ProjectCheckpoint(""), Set.empty, meta, prdMeta, createdAt, edited_at, approvedAt)

                case "case" =>
                  val prdMeta = prdMetaJson.as[CasePrdMeta].fold(throw _, identity)
                  CaseProject(projectId, ownerId, partnerId, status, ProjectCheckpoint(""), Set.empty, meta, prdMeta, createdAt, edited_at, approvedAt)

                case "real" =>
                  val prdMeta = prdMetaJson.as[RealPrdMeta].fold(throw _, identity)
                  RealProject(projectId, ownerId, partnerId, status, ProjectCheckpoint(""), Set.empty, meta, prdMeta, createdAt, edited_at, approvedAt)

                case _ =>
                  // Наверное так?
                  throw new RuntimeException(s"Unknown project type in database: $pType")
            }
            .option

          runDoobie(query)
        }