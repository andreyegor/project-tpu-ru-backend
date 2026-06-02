package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.data.NonEmptyList
import cats.effect.Async
import cats.syntax.all.*
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*

import java.time.Instant
import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.project.*
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.core.domain.project.role.ProjectRole
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.role.ProjectRoleMeta
import ru.tpu.project.core.domain.project.role.ProjectRoleType
import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId
import ru.tpu.project.core.domain.project.tag.ProjectTag
import ru.tpu.project.core.domain.project.tag.ProjectTagId
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectDetailsUpdate
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectUpdate
import ru.tpu.project.core.domain.skill.Skill
import ru.tpu.project.core.domain.skill.SkillId
import ru.tpu.project.core.domain.user.UserId

object ProjectDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): ProjectRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new ProjectRepository[F]:
      override def create(p: CreateProjectPayload): EitherT[F, RepositoryError, Unit] =
        val (realPartnerId: Option[String], userPartnerId: Option[Int]) = p.partnerId match
          case partner: ProjectPartnerId =>
            (Some(partner.value.asInstanceOf[String]), None)

        val (projectType, insertDetails) = p match
          case s: CreateStudyProjectPayload =>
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

          case c: CreateCaseProjectPayload =>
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

          case r: CreateRealProjectPayload =>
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
                        ${p.checkpoints.value},
                        ${p.createdAt},
                        ${p.editedAt},
                        ${p.approvedAt}
                      )
                    """.update.run
          _ <- insertDetails

          _ <- p.roles.toList.traverse { role =>
            for {
              _ <- sql"""
                        INSERT INTO project_roles (
                          role_id, project_id, places_count, min_places_count, role_type_id, meta_description
                        ) VALUES (
                          ${role.roleId.value}, ${p.id.value}, ${role.placesCount},
                          ${role.minPlacesCount}, ${role.roleType.id.value}, ${role.meta.description.value}
                        )
                      """.update.run
              _ <- role.skills.toList.traverse { skill =>
                sql"""
                    INSERT INTO project_role_skills (role_id, skill_id)
                    VALUES (${role.roleId.value}, ${skill.skillId.value})
                    ON CONFLICT (role_id, skill_id) DO NOTHING
                  """.update.run
              }

              _ <- p.tags.toList.traverse { tagId =>
                sql"""
                INSERT INTO project_tags (project_id, tag_id)
                VALUES (${p.id.value}, ${tagId.value})
              """.update.run
              }
            } yield ()
          }
        } yield ()

        runDoobie(transaction).map(_ => ())

      override inline def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]] =
        findMany(List(id)).map(_.headOption)

      override def findMany(ids: List[ProjectId]): EitherT[F, RepositoryError, List[Project]] =
        if ids.isEmpty then EitherT.pure(List.empty)
        else
          val idStrs = NonEmptyList.fromListUnsafe(ids.map(_.value))
          val query: ConnectionIO[List[Project]] = for {

            baseRows <- (fr"""
              SELECT p.project_id, p.owner_id, p.real_partner_id, p.user_partner_id,
                     (SELECT type_name FROM project_types_catalog WHERE type_id = p.type_id),
                     (SELECT status_name FROM project_statuses_catalog WHERE status_id = p.status_id),
                     p.checkpoint_id, p.created_at, p.edited_at, p.approved_at
              FROM projects p WHERE""" ++ Fragments.in(fr"p.project_id", idStrs))
              .query[(String, Int, Option[String], Option[Int], String, String, String, Instant, Option[Instant], Option[Instant])]
              .to[List]

            partnersEither = baseRows.traverse { case (pId, _, realPartId, _, _, _, _, _, _, _) =>
              realPartId match
                case Some(rId) => Right(pId -> ProjectPartnerId(NanoId.unsafe(rId), None))
                case None      => Left(new IllegalStateException(s"Project $pId has no partner!"))
            }
            partners <- partnersEither.liftTo[ConnectionIO]
            partnerByProject = partners.toMap

            checkpointIdNel = NonEmptyList.fromList(baseRows.map(_._7).distinct)

            checkpointNameById <- checkpointIdNel match
              case None => FC.pure(Map.empty[String, String])
              case Some(cIds) =>
                (fr"SELECT checkpoints_id, name FROM checkpoints WHERE" ++
                  Fragments.in(fr"checkpoints_id", cIds))
                  .query[(String, String)].to[List].map(_.toMap)

            checkpointItemsById <- checkpointIdNel match
              case None => FC.pure(Map.empty[String, List[ProjectCheckpoint]])
              case Some(cIds) =>
                (fr"SELECT checkpoints_id, title, deadline FROM checkpoint_items WHERE" ++
                  Fragments.in(fr"checkpoints_id", cIds) ++ fr"ORDER BY deadline ASC")
                  .query[(String, String, LocalDate)].to[List]
                  .map(_.groupMap(_._1)(t => ProjectCheckpoint(SafeString.trust(t._2), t._3)))

            roleRows <- (fr"""
              SELECT pr.role_id, pr.project_id, pr.places_count, pr.min_places_count,
                     pr.role_type_id, c.name, pr.meta_description
              FROM project_roles pr
              LEFT JOIN project_role_types_catalog c ON pr.role_type_id = c.role_type_id
              WHERE""" ++ Fragments.in(fr"pr.project_id", idStrs))
              .query[(String, String, Int, Int, String, String, String)].to[List]

            placesRows <- (fr"""
              SELECT p.role_id, p.user_id FROM project_role_places p
              JOIN project_roles r ON p.role_id = r.role_id
              WHERE""" ++ Fragments.in(fr"r.project_id", idStrs))
              .query[(String, Int)].to[List]
            placesByRole = placesRows.groupMap(_._1)(_._2)

            skillsRows <- (fr"""
              SELECT prs.role_id, s.skill_id, s.skill_name
              FROM project_role_skills prs
              JOIN project_roles pr ON prs.role_id = pr.role_id
              JOIN skills s ON prs.skill_id = s.skill_id
              WHERE""" ++ Fragments.in(fr"pr.project_id", idStrs))
              .query[(String, String, String)].to[List]
            skillsByRole = skillsRows.groupMap(_._1)(t => (t._2, t._3))

            rolesEither = roleRows.traverse { case (rId, pId, pCount, mpCount, rtId, rtName, mDesc) =>
              ProjectRole.create(
                ProjectRoleId.unsafe(rId),
                ProjectRoleType(ProjectRoleTypeId.unsafe(rtId), SafeString.trust(rtName)),
                pCount, mpCount,
                placesByRole.getOrElse(rId, List.empty).map(UserId.apply).toSet,
                skillsByRole.getOrElse(rId, List.empty)
                  .map { case (sid, sn) => Skill(SkillId.unsafe(sid), SafeString.trust(sn)) }.toSet,
                ProjectRoleMeta(SafeString.trust(mDesc))
              ).map(pId -> _)
            }
            roles <- rolesEither.leftMap(e => new IllegalStateException(s"Invalid role in DB: $e")).liftTo[ConnectionIO]
            rolesByProject = roles.groupMap(_._1)(_._2)

            tagsRows <- (fr"""
              SELECT pt.project_id, pt.tag_id, t.tag_name
              FROM project_tags pt
              JOIN tags t ON pt.tag_id = t.tag_id
              WHERE""" ++ Fragments.in(fr"pt.project_id", idStrs))
              .query[(String, String, String)].to[List]
            tagsByProject = tagsRows.groupMap(_._1)(t => ProjectTag(ProjectTagId.unsafe(t._2), SafeString.trust(t._3)))

            byType = baseRows.groupBy(_._5)

            studyDetailById <- NonEmptyList.fromList(byType.getOrElse("Study", Nil).map(_._1)) match
              case None => FC.pure(Map.empty[String, (String, String, String, String, List[String])])
              case Some(sIds) =>
                (fr"SELECT project_id, title, description, problem, goal, mvp FROM study_project_details WHERE" ++
                  Fragments.in(fr"project_id", sIds))
                  .query[(String, String, String, String, String, List[String])].to[List]
                  .map(_.map(r => r._1 -> (r._2, r._3, r._4, r._5, r._6)).toMap)

            caseDetailById <- NonEmptyList.fromList(byType.getOrElse("Case", Nil).map(_._1)) match
              case None => FC.pure(Map.empty[String, (String, String, String, String, String, List[String], List[String])])
              case Some(cIds) =>
                (fr"SELECT project_id, title, description, problem, context, audience, requirements, mvp FROM case_project_details WHERE" ++
                  Fragments.in(fr"project_id", cIds))
                  .query[(String, String, String, String, String, String, List[String], List[String])].to[List]
                  .map(_.map(r => r._1 -> (r._2, r._3, r._4, r._5, r._6, r._7, r._8)).toMap)

            realDetailById <- NonEmptyList.fromList(byType.getOrElse("Real", Nil).map(_._1)) match
              case None => FC.pure(Map.empty[String, (String, String, String, String, String, String, List[String], List[String])])
              case Some(rIds) =>
                (fr"SELECT project_id, title, description, product_vision, project_goal, business_goal, audience, requirements, metrics FROM real_project_details WHERE" ++
                  Fragments.in(fr"project_id", rIds))
                  .query[(String, String, String, String, String, String, String, List[String], List[String])].to[List]
                  .map(_.map(r => r._1 -> (r._2, r._3, r._4, r._5, r._6, r._7, r._8, r._9)).toMap)

            projectsEither = baseRows.traverse:
              case (pId, oId, _, _, typeName, statusName, checkId, createdAt, editedAt, approvedAt) =>
                val id         = ProjectId.unsafe(pId)
                val partner    = partnerByProject(pId)
                val status     = ProjectStatus.valueOf(statusName)
                val checkName  = checkpointNameById.getOrElse(checkId, "")
                val checkItems = checkpointItemsById.getOrElse(checkId, List.empty)
                val checkpoints = ProjectCheckpoints(ProjectCheckpointId.unsafe(checkId), SafeString.trust(checkName), checkItems)
                val roles      = rolesByProject.getOrElse(pId, List.empty).toSet
                val tags       = tagsByProject.getOrElse(pId, List.empty).toSet
                val owner      = UserId(oId)

                typeName match
                  case "Study" =>
                    studyDetailById.get(pId)
                      .toRight(new IllegalStateException(s"Missing study details for $pId"))
                      .map { case (title, desc, prob, goal, mvp) =>
                        StudyProject(id, owner, partner, status, checkpoints, roles, tags,
                          ProjectMeta(SafeString.trust(title), SafeString.trust(desc)),
                          StudyPrdMeta(SafeString.trust(prob), SafeString.trust(goal),
                            LimitedList.trust(mvp.map(SafeString.trust))),
                          createdAt, editedAt, approvedAt)
                      }
                  case "Case" =>
                    caseDetailById.get(pId)
                      .toRight(new IllegalStateException(s"Missing case details for $pId"))
                      .map { case (title, desc, prob, ctx, aud, reqs, mvp) =>
                        CaseProject(id, owner, partner, status, checkpoints, roles, tags,
                          ProjectMeta(SafeString.trust(title), SafeString.trust(desc)),
                          CasePrdMeta(SafeString.trust(prob), SafeString.trust(ctx), SafeString.trust(aud),
                            LimitedList.trust(reqs.map(SafeString.trust)),
                            LimitedList.trust(mvp.map(SafeString.trust))),
                          createdAt, editedAt, approvedAt)
                      }
                  case "Real" =>
                    realDetailById.get(pId)
                      .toRight(new IllegalStateException(s"Missing real details for $pId"))
                      .map { case (title, desc, pv, pg, bg, aud, reqs, metrics) =>
                        RealProject(id, owner, partner, status, checkpoints, roles, tags,
                          ProjectMeta(SafeString.trust(title), SafeString.trust(desc)),
                          RealPrdMeta(SafeString.trust(pv), SafeString.trust(pg), SafeString.trust(bg),
                            LimitedList.trust(metrics.map(SafeString.trust)),
                            SafeString.trust(aud),
                            LimitedList.trust(reqs.map(SafeString.trust))),
                          createdAt, editedAt, approvedAt)
                      }
                  case unknown =>
                    Left(new IllegalStateException(s"Unknown project type: $unknown"))
            projects <- projectsEither.liftTo[ConnectionIO]

          } yield
            val projectById = projects.map(p => p.id -> p).toMap
            ids.flatMap(id => projectById.get(id))

          runDoobie(query)

      override def delete(id: ProjectId): EitherT[F, RepositoryError, Unit] =
        val query: ConnectionIO[Unit] =
          sql"DELETE FROM projects WHERE project_id = ${id.value}".update.run.void

        runDoobie(query)

      override def updateProjectAggregated(projectId: ProjectId, updateDto: DtoProjectUpdate): EitherT[F, RepositoryError, Unit] =
        val transaction: ConnectionIO[Unit] = for {
          _ <- updateDto.details match
            case s: DtoProjectDetailsUpdate.Study =>
              sql"UPDATE study_project_details SET title=${s.title}, description=${s.description}, problem=${s.problem}, goal=${s.goal}, mvp=${s.mvp} WHERE project_id=${projectId.value}".update.run.void
            case c: DtoProjectDetailsUpdate.Case =>
              sql"UPDATE case_project_details SET title=${c.title}, description=${c.description}, problem=${c.problem}, context=${c.context}, audience=${c.audience}, requirements=${c.requirements}, mvp=${c.mvp} WHERE project_id=${projectId.value}".update.run.void
            case r: DtoProjectDetailsUpdate.Real =>
              sql"UPDATE real_project_details SET title=${r.title}, description=${r.description}, product_vision=${r.productVision}, project_goal=${r.projectGoal}, business_goal=${r.businessGoal}, audience=${r.audience}, requirements=${r.requirements}, metrics=${r.metrics} WHERE project_id=${projectId.value}".update.run.void

          _ <- sql"UPDATE projects SET edited_at = NOW() WHERE project_id=${projectId.value}".update.run.void

          _ <- updateDto.roleIdsToDelete.toList.traverse { id =>
            sql"DELETE FROM project_roles WHERE role_id=${id.value} AND project_id=${projectId.value}".update.run
          }

          _ <- updateDto.rolesToUpdate.traverse { case (roleId, data) =>
            sql"""
              UPDATE project_roles
              SET places_count = ${data.placesCount},
                  min_places_count = ${data.minPlacesCount},
                  role_type_id = ${data.roleTypeId.value},
                  meta_description = ${data.metaDescription}
              WHERE role_id = ${roleId.value}
            """.update.run
          }

          _ <- updateDto.rolesToInsert.traverse { data =>
            val newRoleId: ProjectRoleId = ProjectRoleId.random
            sql"""
              INSERT INTO project_roles (
                role_id, project_id, places_count, min_places_count, role_type_id, meta_description
              ) VALUES (
                ${newRoleId.value},
                ${projectId.value},
                ${data.placesCount},
                ${data.minPlacesCount},
                ${data.roleTypeId.value},
                ${data.metaDescription}
              )
            """.update.run
          }

          _ <- updateDto.tagsToDelete.toList.traverse { tagId =>
            sql"DELETE FROM project_tags WHERE project_id=${projectId.value} AND tag_id=${tagId.value}".update.run
          }

          _ <- updateDto.tagsToInsert.toList.traverse { tagId =>
            sql"INSERT INTO project_tags (project_id, tag_id) VALUES (${projectId.value}, ${tagId.value})".update.run
          }

        } yield ()

        runDoobie(transaction)

      override def findAllIds(): EitherT[F, RepositoryError, List[ProjectId]] =
        val ids = sql"SELECT project_id FROM projects"
          .query[String]
          .to[List]
          .map(_.map(ProjectId.unsafe))
        
        runDoobie(ids)

      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]): EitherT[F, RepositoryError, Set[ProjectRoleId]] =
        val idsAsStrings: NonEmptyList[String] = roleIds.map(_.value)

        val queryFragment = fr"SELECT DISTINCT role_id FROM project_role_places WHERE" ++ Fragments.in(fr"role_id", idsAsStrings)

        val query = queryFragment
          .query[String]
          .map(ProjectRoleId.unsafe)
          .to[List]
          .map(_.toSet)

        runDoobie(query)
