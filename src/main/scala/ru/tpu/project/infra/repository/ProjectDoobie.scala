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

        val (projectType, insertDetails: ConnectionIO[Unit]) = p match
          case s: CreateStudyProjectPayload =>
            val keyFuncArray = s.prdMeta.keyFunctionality.value.map(_.value)
            val query =
              sql"""
                        INSERT INTO study_project_details (project_id, prerequisites, project_goal, key_functionality)
                        VALUES (
                          ${p.id.value},
                          ${s.prdMeta.prerequisites.value},
                          ${s.prdMeta.projectGoal.value},
                          $keyFuncArray
                        )
                      """.update.run.void
            ("Study", query)

          case c: CreateCaseProjectPayload =>
            val functionalArray = c.prdMeta.functional.map(_.value)
            val insertCaseDetails =
              sql"""
                        INSERT INTO case_project_details (project_id, prerequisites, project_goal, functional, problem_statement)
                        VALUES (
                          ${p.id.value},
                          ${c.prdMeta.prerequisites.value},
                          ${c.prdMeta.projectGoal.value},
                          $functionalArray,
                          ${c.prdMeta.problemStatement.value}
                        )
                      """.update.run.void

            val insertAudience = c.prdMeta.audience.value.zipWithIndex.traverse { case (seg, idx) =>
              val segmentNumber = idx + 1
              sql"""
                        INSERT INTO project_audiences (project_id, segment_number, title, min_age, max_age, description)
                        VALUES (
                          ${p.id.value},
                          $segmentNumber,
                          ${seg.title.value},
                          ${seg.minAge},
                          ${seg.maxAge},
                          ${seg.description.value}
                        )
                      """.update.run
            }.void

            ("Case", insertCaseDetails >> insertAudience)

          case r: CreateRealProjectPayload =>
            val functionalArray = r.prdMeta.functional.map(_.value)
            val nonFunctionalArray = r.prdMeta.nonFunctional.map(_.value)
            val businessMetricsArray = r.prdMeta.businessMetrics.map(_.value)
            val projectPlanArray = r.prdMeta.projectPlan.map(_.value)

            val insertRealDetails =
              sql"""
                        INSERT INTO real_project_details (
                          project_id, product_vision, project_goal, business_goal,
                          functional, non_functional, business_metrics, project_plan
                        ) VALUES (
                          ${p.id.value},
                          ${r.prdMeta.productVision.value},
                          ${r.prdMeta.projectGoal.value},
                          ${r.prdMeta.businessGoal.value},
                          $functionalArray,
                          $nonFunctionalArray,
                          $businessMetricsArray,
                          $projectPlanArray
                        )
                      """.update.run.void

            val insertAudience = r.prdMeta.audience.value.zipWithIndex.traverse { case (seg, idx) =>
              val segmentNumber = idx + 1
              sql"""
                        INSERT INTO project_audiences (project_id, segment_number, title, min_age, max_age, description)
                        VALUES (
                          ${p.id.value},
                          $segmentNumber,
                          ${seg.title.value},
                          ${seg.minAge},
                          ${seg.maxAge},
                          ${seg.description.value}
                        )
                      """.update.run
            }.void

            ("Real", insertRealDetails >> insertAudience)

        val transaction: ConnectionIO[Unit] = for {
          _ <-
            sql"""
                      INSERT INTO projects (
                        project_id, title, description, type_id, owner_id, real_partner_id, user_partner_id,
                        status_id, checkpoint_id, created_at, edited_at, approved_at
                      ) VALUES (
                        ${p.id.value},
                        ${p.meta.title.value},
                        ${p.meta.description.value},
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

      override def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]] =
        val query: ConnectionIO[Option[Project]] = for {
          baseOpt <- sql"""
                      SELECT p.title, p.description, p.owner_id, p.real_partner_id, p.user_partner_id,
                             (SELECT type_name FROM project_types_catalog WHERE type_id = p.type_id),
                             (SELECT status_name FROM project_statuses_catalog WHERE status_id = p.status_id),
                             p.checkpoint_id, p.created_at, p.edited_at, p.approved_at
                      FROM projects p
                      WHERE p.project_id = ${id.value}
                    """.query[(
            String,
            String,
            Int,
            Option[String],
            Option[Int],
            String,
            String,
            String,
            Instant,
            Option[Instant],
            Option[Instant]
          )].option

          project <- baseOpt match
            case None =>
              Option.empty[Project].pure[ConnectionIO]

            case Some((title, description, oId, realPartId, userPartId, typeName, statusName, checkId, createdAt, editedAt, approvedAt)) =>

              val partnerEither: Either[Throwable, ProjectPartnerId] =
                (realPartId, userPartId) match
                  case (Some(rId), _) => Right(ProjectPartnerId(NanoId.unsafe(rId), None))
                  case _ => Left(new IllegalStateException(s"Project ${id.value} has no partner!"))

              for {
                partner <- partnerEither.liftTo[ConnectionIO]

                checkpointName <- sql"""
                            SELECT name FROM checkpoints WHERE checkpoints_id = $checkId
                           """.query[String].unique

                checkpointRows <- sql"""
                            SELECT title, deadline
                            FROM checkpoint_items
                            WHERE checkpoints_id = $checkId
                            ORDER BY deadline ASC
                           """.query[(String, LocalDate)].to[List]

                checkpointsList = checkpointRows.map { case (title, deadline) =>
                  ProjectCheckpoint(SafeString.trust(title), deadline)
                }

                checkpoints = ProjectCheckpoints(ProjectCheckpointId.unsafe(checkId), SafeString.trust(checkpointName), checkpointsList)

                roleRows <- sql"""
                            SELECT pr.role_id, pr.places_count, pr.min_places_count, pr.role_type_id, c.name, pr.meta_description
                            FROM project_roles pr
                            LEFT JOIN project_role_types_catalog c ON pr.role_type_id = c.role_type_id
                            WHERE pr.project_id = ${id.value}
                           """.query[(String, Int, Int, String, String, String)].to[List]

                placesRows <- sql"""
                            SELECT p.role_id, p.user_id
                            FROM project_role_places p
                            JOIN project_roles r ON p.role_id = r.role_id
                            WHERE r.project_id = ${id.value}
                           """.query[(String, Int)].to[List]

                skillsRows <- sql"""
                            SELECT prs.role_id, s.skill_id, s.skill_name
                            FROM project_role_skills prs
                            JOIN project_roles pr ON prs.role_id = pr.role_id
                            JOIN skills s ON prs.skill_id = s.skill_id
                            WHERE pr.project_id = ${id.value}
                           """.query[(String, String, String)].to[List]

                placesByRole: Map[String, List[Int]] = placesRows.groupMap(_._1)(_._2)

                skillsByRole: Map[String, List[(String, String)]] = skillsRows.groupMap(_._1)(t => (t._2, t._3))

                tagsRows <- sql"""
                            SELECT pt.tag_id, t.tag_name
                            FROM project_tags pt
                            JOIN tags t ON pt.tag_id = t.tag_id
                            WHERE pt.project_id = ${id.value}
                           """.query[(String, String)].to[List]

                tagsSet = tagsRows.map { case (tId, tName) =>
                  ProjectTag(ProjectTagId.unsafe(tId), SafeString.trust(tName))
                }.toSet

                rolesEither = roleRows.traverse { case (rId, pCount, mpCount, rtId, rtName, mDesc) =>
                  val userIds = placesByRole.getOrElse(rId, List.empty)
                  val skillData = skillsByRole.getOrElse(rId, List.empty)
                  val skills = skillData.map { case (skillId, skillName) =>
                    Skill(
                      skillId = SkillId.unsafe(skillId),
                      skillName = SafeString.trust(skillName)
                    )
                  }.toSet

                  ProjectRole.create(
                    ProjectRoleId.unsafe(rId),
                    ProjectRoleType.apply(ProjectRoleTypeId.unsafe(rtId), SafeString.trust(rtName)),
                    pCount, mpCount,
                    userIds.map(UserId.apply).toSet,
                    skills,
                    ProjectRoleMeta(SafeString.trust(mDesc))
                  )
                }

                roles <- rolesEither.leftMap(err => new IllegalStateException(s"Invalid role in DB: $err")).liftTo[ConnectionIO]

                meta = ProjectMeta(SafeString.trust(title), SafeString.trust(description))

                audienceRows <- sql"""
                            SELECT title, min_age, max_age, description
                            FROM project_audiences
                            WHERE project_id = ${id.value}
                            ORDER BY segment_number ASC
                           """.query[(String, Option[Int], Option[Int], String)].to[List]

                audienceList = LimitedList.trust[1, 3, AudienceSegment](audienceRows.map { case (t, minA, maxA, desc) =>
                  AudienceSegment(SafeString.trust(t), minA, maxA, SafeString.trust(desc))
                })

                proj <- typeName match
                  case "Study" =>
                    sql"""
                                SELECT prerequisites, project_goal, key_functionality
                                FROM study_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, List[String])]
                      .unique
                      .map { case (prereq, goal, keyFuncArr) =>
                        val prdMeta = StudyPrdMeta(
                          SafeString.trust(prereq), SafeString.trust(goal),
                          LimitedList.trust(keyFuncArr.map(SafeString.trust))
                        )
                        Some(StudyProject(id, UserId(oId), partner,
                          ProjectStatus.valueOf(statusName), checkpoints,
                          roles.toSet, tagsSet, meta, prdMeta, createdAt, editedAt, approvedAt))
                      }

                  case "Case" =>
                    sql"""
                                SELECT prerequisites, project_goal, functional, problem_statement
                                FROM case_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, List[String], String)]
                      .unique
                      .map { case (prereq, goal, funcArr, prob) =>
                        val prdMeta = CasePrdMeta(
                          SafeString.trust(prereq), audienceList, SafeString.trust(goal),
                          funcArr.map(SafeString.trust), SafeString.trust(prob)
                        )
                        Some(CaseProject(id, UserId(oId), partner,
                          ProjectStatus.valueOf(statusName), checkpoints,
                          roles.toSet, tagsSet, meta, prdMeta, createdAt, editedAt, approvedAt))
                      }

                  case "Real" =>
                    sql"""
                                SELECT product_vision, project_goal, business_goal,
                                       functional, non_functional, business_metrics, project_plan
                                FROM real_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, String, List[String], List[String], List[String], List[String])]
                      .unique
                      .map { case (pv, pg, bg, funcArr, nonFuncArr, metricsArr, planArr) =>
                        val prdMeta = RealPrdMeta(
                          SafeString.trust(pv), audienceList, SafeString.trust(pg), SafeString.trust(bg),
                          funcArr.map(SafeString.trust), nonFuncArr.map(SafeString.trust),
                          metricsArr.map(SafeString.trust), planArr.map(SafeString.trust)
                        )
                        Some(RealProject(id, UserId(oId), partner,
                          ProjectStatus.valueOf(statusName), checkpoints,
                          roles.toSet, tagsSet, meta, prdMeta, createdAt, editedAt, approvedAt))
                      }

                  case unknown =>
                    doobie.FC.raiseError(new IllegalStateException(s"Unknown project type in DB: $unknown"))
              } yield proj
          } yield project

        runDoobie(query)

      override def delete(id: ProjectId): EitherT[F, RepositoryError, Unit] =
        val query: ConnectionIO[Unit] =
          sql"DELETE FROM projects WHERE project_id = ${id.value}".update.run.void

        runDoobie(query)

      override def updateProjectAggregated(projectId: ProjectId, updateDto: DtoProjectUpdate): EitherT[F, RepositoryError, Unit] =
        val transaction: ConnectionIO[Unit] = for {
          _ <- updateDto.details match
            case s: DtoProjectDetailsUpdate.Study =>
              for {
                _ <- sql"UPDATE projects SET title = ${s.title}, description = ${s.description} WHERE project_id = ${projectId.value}".update.run.void
                _ <- sql"UPDATE study_project_details SET prerequisites=${s.prerequisites}, project_goal=${s.projectGoal}, key_functionality=${s.keyFunctionality} WHERE project_id=${projectId.value}".update.run.void
              } yield ()
            case c: DtoProjectDetailsUpdate.Case =>
              for {
                _ <- sql"UPDATE projects SET title = ${c.title}, description = ${c.description} WHERE project_id = ${projectId.value}".update.run.void
                _ <- sql"UPDATE case_project_details SET prerequisites=${c.prerequisites}, project_goal=${c.projectGoal}, functional=${c.functional}, problem_statement=${c.problemStatement} WHERE project_id=${projectId.value}".update.run.void
                _ <- sql"DELETE FROM project_audiences WHERE project_id = ${projectId.value}".update.run.void
                _ <- c.audience.zipWithIndex.traverse { case (seg, idx) =>
                  val segmentNumber = idx + 1
                  sql"""
                    INSERT INTO project_audiences (project_id, segment_number, title, min_age, max_age, description)
                    VALUES (${projectId.value}, $segmentNumber, ${seg.title}, ${seg.minAge}, ${seg.maxAge}, ${seg.description})
                  """.update.run
                }
              } yield ()
            case r: DtoProjectDetailsUpdate.Real =>
              for {
                _ <- sql"UPDATE projects SET title = ${r.title}, description = ${r.description} WHERE project_id = ${projectId.value}".update.run.void
                _ <- sql"UPDATE real_project_details SET product_vision=${r.productVision}, project_goal=${r.projectGoal}, business_goal=${r.businessGoal}, functional=${r.functional}, non_functional=${r.nonFunctional}, business_metrics=${r.businessMetrics}, project_plan=${r.projectPlan} WHERE project_id=${projectId.value}".update.run.void
                _ <- sql"DELETE FROM project_audiences WHERE project_id = ${projectId.value}".update.run.void
                _ <- r.audience.zipWithIndex.traverse { case (seg, idx) =>
                  val segmentNumber = idx + 1
                  sql"""
                    INSERT INTO project_audiences (project_id, segment_number, title, min_age, max_age, description)
                    VALUES (${projectId.value}, $segmentNumber, ${seg.title}, ${seg.minAge}, ${seg.maxAge}, ${seg.description})
                  """.update.run
                }
              } yield ()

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

      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]): EitherT[F, RepositoryError, Set[ProjectRoleId]] =
        val idsAsStrings: NonEmptyList[String] = roleIds.map(_.value)

        val queryFragment = fr"SELECT DISTINCT role_id FROM project_role_places WHERE" ++ Fragments.in(fr"role_id", idsAsStrings)

        val query = queryFragment
          .query[String]
          .map(ProjectRoleId.unsafe)
          .to[List]
          .map(_.toSet)

        runDoobie(query)

      override def updateStatus(
        id: ProjectId,
        status: ProjectStatus,
        approvedAt: Option[Instant]
      ): EitherT[F, RepositoryError, Unit] =
        val query =
          sql"""
            UPDATE projects
            SET status_id = (SELECT status_id FROM project_statuses_catalog WHERE status_name = ${status.toString}),
                approved_at = $approvedAt
            WHERE project_id = ${id.value}
          """.update.run.void

        runDoobie(query)
