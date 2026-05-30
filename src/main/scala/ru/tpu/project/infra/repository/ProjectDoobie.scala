package ru.tpu.project.infra.repository

import cats.effect.Async
import cats.syntax.all.*
import cats.data.{EitherT, NonEmptyList}
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*
import doobie.implicits.javatimedrivernative.*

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
import ru.tpu.project.core.domain.skill.Skill
import ru.tpu.project.core.domain.skill.SkillId
import ru.tpu.project.core.domain.project.role.{ProjectRole, ProjectRoleId, ProjectRoleMeta, ProjectRoleType, ProjectRoleTypeId}
import ru.tpu.project.core.domain.project.tag.{ProjectTag, ProjectTagId}
import ru.tpu.project.core.domain.project.usecase.dto.{DtoProjectDetailsUpdate, DtoProjectUpdate}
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

      override def find(id: ProjectId): EitherT[F, RepositoryError, Option[Project]] =
        val query: ConnectionIO[Option[Project]] = for {
          baseOpt <- sql"""
                      SELECT p.owner_id, p.real_partner_id, p.user_partner_id,
                             (SELECT type_name FROM project_types_catalog WHERE type_id = p.type_id),
                             (SELECT status_name FROM project_statuses_catalog WHERE status_id = p.status_id),
                             p.checkpoint_id, p.created_at, p.edited_at, p.approved_at
                      FROM projects p
                      WHERE p.project_id = ${id.value}
                    """.query[(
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

            case Some((oId, realPartId, userPartId, typeName, statusName, checkId, createdAt, editedAt, approvedAt)) =>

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
                            SELECT role_id, places_count, min_places_count, role_type_id, project_role_types_catalog.name, meta_description
                            FROM project_roles
                            LEFT JOIN project_role_types_catalog ON project_roles.role_type_id = project_role_types_catalog.role_type_id
                            WHERE project_id = ${id.value}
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

                proj <- typeName match
                  case "Study" =>
                    sql"""
                                SELECT title, description, problem, goal, mvp
                                FROM study_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, String, String, List[String])]
                      .unique
                      .map { case (title, desc, prob, goal, mvpArr) =>
                        val meta = ProjectMeta(SafeString.trust(title), SafeString.trust(desc))
                        val prdMeta = StudyPrdMeta(
                          SafeString.trust(prob), SafeString.trust(goal),
                          LimitedList.trust(mvpArr.map(SafeString.trust))
                        )
                        Some(StudyProject(id, UserId(oId), partner,
                          ProjectStatus.valueOf(statusName), checkpoints,
                          roles.toSet, tagsSet, meta, prdMeta, createdAt, editedAt, approvedAt))
                      }

                  case "Case" =>
                    sql"""
                                SELECT title, description, problem, context, audience, requirements, mvp
                                FROM case_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, String, String, String, List[String], List[String])]
                      .unique
                      .map { case (title, desc, prob, ctx, aud, reqs, mvpArr) =>
                        val meta = ProjectMeta(SafeString.trust(title), SafeString.trust(desc))
                        val prdMeta = CasePrdMeta(
                          SafeString.trust(prob), SafeString.trust(ctx), SafeString.trust(aud),
                          LimitedList.trust(reqs.map(SafeString.trust)),
                          LimitedList.trust(mvpArr.map(SafeString.trust))
                        )
                        Some(CaseProject(id, UserId(oId), partner,
                          ProjectStatus.valueOf(statusName), checkpoints,
                          roles.toSet, tagsSet, meta, prdMeta, createdAt, editedAt, approvedAt))
                      }

                  case "Real" =>
                    sql"""
                                SELECT title, description, product_vision, project_goal,
                                       business_goal, audience, requirements, metrics
                                FROM real_project_details
                                WHERE project_id = ${id.value}
                              """.query[(String, String, String, String, String, String, List[String], List[String])]
                      .unique
                      .map { case (title, desc, pv, pg, bg, aud, reqs, metricsArr) =>
                        val meta = ProjectMeta(SafeString.trust(title), SafeString.trust(desc))
                        val prdMeta = RealPrdMeta(
                          SafeString.trust(pv), SafeString.trust(pg), SafeString.trust(bg),
                          LimitedList.trust(metricsArr.map(SafeString.trust)),
                          SafeString.trust(aud),
                          LimitedList.trust(reqs.map(SafeString.trust))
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

//      override def getRolesByProjectId(id: ProjectId): EitherT[F, RepositoryError, List[ProjectRole]] =
//        val query: ConnectionIO[List[ProjectRole]] = for {
//            roleRows <- sql"""
//                SELECT
//                  pr.role_id,
//                  pr.places_count,
//                  pr.min_places_count,
//                  pr.meta_name,
//                  pr.meta_description,
//                  prp.user_id
//                FROM project_roles pr
//                LEFT JOIN project_role_places prp ON pr.role_id = prp.role_id
//                WHERE pr.project_id = ${id.value}
//              """.query[(String, Int, Int, String, String, Option[Int])].to[List]
//
//            skillsRows <- sql"""
//                SELECT prs.role_id, s.skill_id, s.skill_name
//                FROM project_role_skills prs
//                JOIN project_roles pr ON prs.role_id = pr.role_id
//                JOIN skills s ON prs.skill_id = s.skill_id
//                WHERE pr.project_id = ${id.value}
//              """.query[(String, String, String)].to[List]
//
//            skillsByRole = skillsRows.groupMap(_._1)(t => (t._2, t._3))
//
//            groupedRoles = roleRows.groupMap(
//              row => (row._1, row._2, row._3, row._4, row._5)
//            )(
//              row => row._6
//            )
//
//            projectRoles = groupedRoles.toList.map { case ((roleIdStr, placesCount, minPlaces, metaName, metaDesc), userIdsOpt) =>
//
//              val usersSet: Set[UserId] = userIdsOpt.flatten.map(UserId(_)).toSet
//
//              val skillData = skillsByRole.getOrElse(roleIdStr, List.empty)
//              val skillsSet: Set[Skill] = skillData.map { case (skillId, skillName) =>
//                Skill(
//                  skillId = SkillId.unsafe(skillId),
//                  skillName = SafeString.trust(skillName)
//                )
//              }.toSet
//
//              val meta = ProjectRoleMeta(
//                name = SafeString.trust[4, 64](metaName),
//                description = SafeString.trust[4, 512](metaDesc)
//              )
//
//              ProjectRole.create(
//                roleId = ProjectRoleId.unsafe(roleIdStr),
//                placesCount = placesCount,
//                minPlacesCount = minPlaces,
//                places = usersSet,
//                meta = meta,
//                skills = skillsSet
//              ).fold(
//                err => throw new IllegalStateException(s"Corrupt data in DB for role $roleIdStr: ${err.msg}"),
//                validRole => validRole
//              )
//            }
//
//          } yield projectRoles
//
//          runDoobie(query)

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
                  meta_description = ${data.metaDescription.value}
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
                ${data.metaDescription.value}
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

      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]): EitherT[F, RepositoryError, Set[ProjectRoleId]] = {
        val idsAsStrings: NonEmptyList[String] = roleIds.map(_.value)

        val queryFragment = fr"SELECT DISTINCT role_id FROM project_role_places WHERE" ++ Fragments.in(fr"role_id", idsAsStrings)

        val query = queryFragment
          .query[String]
          .map(ProjectRoleId.unsafe)
          .to[List]
          .map(_.toSet)

        runDoobie(query)
      }