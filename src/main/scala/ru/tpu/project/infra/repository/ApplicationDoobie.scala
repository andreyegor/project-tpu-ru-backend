package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all.*
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*
import doobie.util.fragment.Fragment

import java.time.Instant

import ru.tpu.project.core.algebra.repository.application.ApplicationRepository
import ru.tpu.project.core.algebra.repository.application.FindUserApplicationsResult
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplication
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationId
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationMeta
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationStatus
import ru.tpu.project.core.domain.user.UserId

object ApplicationDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): ApplicationRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new ApplicationRepository[F]:

      override def create(application: ProjectRoleApplication): EitherT[F, RepositoryError, Unit] =
        val query =
          sql"""
            INSERT INTO project_role_applications
              (application_id, role_id, user_id, application_status_id, description, created_at)
            VALUES (
              ${application.applicationID},
              ${application.roleID},
              ${application.studentID},
              (SELECT application_status_id FROM project_role_applications_statuses_catalog
               WHERE application_status_name = ${application.status.name}),
              ${application.meta.description},
              ${application.createdAt}
            )
          """.update.run.void
        runDoobie(query)

      override def findById(id: ProjectRoleApplicationId): EitherT[F, RepositoryError, Option[ProjectRoleApplication]] =
        val query =
          sql"""
            SELECT a.application_id, a.role_id, a.user_id,
                   s.application_status_name, a.description, a.created_at
            FROM project_role_applications a
            JOIN project_role_applications_statuses_catalog s
              ON a.application_status_id = s.application_status_id
            WHERE a.application_id = $id
          """.query[(ProjectRoleApplicationId, ProjectRoleId, UserId, ProjectRoleApplicationStatus, SafeString[4, 256], Instant)]
            .map { case (appId, roleId, userId, status, description, createdAt) =>
              ProjectRoleApplication(
                applicationID = appId,
                studentID = userId,
                roleID = roleId,
                createdAt = createdAt,
                status = status,
                meta = ProjectRoleApplicationMeta(description)
              )
            }
            .option
        runDoobie(query)

      override def updateStatus(
        id: ProjectRoleApplicationId,
        status: ProjectRoleApplicationStatus
      ): EitherT[F, RepositoryError, Unit] =
        val query =
          sql"""
            UPDATE project_role_applications
            SET application_status_id = (
              SELECT application_status_id FROM project_role_applications_statuses_catalog
              WHERE application_status_name = ${status.name}
            )
            WHERE application_id = $id
          """.update.run.void
        runDoobie(query)

      override def approve(
        applicationId: ProjectRoleApplicationId,
        studentId: UserId,
        roleId: ProjectRoleId
      ): EitherT[F, RepositoryError, (approved: Boolean, hasFreeSpots: Boolean)] =
        val transaction: ConnectionIO[(approved: Boolean, hasFreeSpots: Boolean)] = for {
          _ <- sql"SELECT 1 FROM project_roles WHERE role_id = $roleId FOR UPDATE"
            .query[Int].unique
          hasSpots <-
            sql"""
              SELECT (r.places_count - COUNT(p.user_id)) > 0
              FROM project_roles r
              LEFT JOIN project_role_places p ON p.role_id = r.role_id
              WHERE r.role_id = $roleId
              GROUP BY r.places_count
            """.query[Boolean].unique
          result <-
            if !hasSpots then FC.pure((approved = false, hasFreeSpots = false))
            else
              for {
                _ <-
                  sql"""
                    UPDATE project_role_applications
                    SET application_status_id = (
                      SELECT application_status_id FROM project_role_applications_statuses_catalog
                      WHERE application_status_name = ${ProjectRoleApplicationStatus.Approved.name}
                    )
                    WHERE application_id = $applicationId
                  """.update.run.void
                _ <-
                  sql"""
                    INSERT INTO project_role_places (role_id, user_id)
                    VALUES ($roleId, $studentId)
                  """.update.run.void
                hasFreeSpots <-
                  sql"""
                    SELECT (r.places_count - COUNT(p.user_id)) > 0
                    FROM project_roles r
                    LEFT JOIN project_role_places p ON p.role_id = r.role_id
                    WHERE r.role_id = $roleId
                    GROUP BY r.places_count
                  """.query[Boolean].unique
              } yield (approved = true, hasFreeSpots = hasFreeSpots)
        } yield result
        runDoobie(transaction)

      override def closePendingForRole(
        roleId: ProjectRoleId
      ): EitherT[F, RepositoryError, Unit] =
        val query =
          sql"""
            UPDATE project_role_applications
            SET application_status_id = (
              SELECT application_status_id FROM project_role_applications_statuses_catalog
              WHERE application_status_name = ${ProjectRoleApplicationStatus.Closed.name}
            )
            WHERE role_id = $roleId
              AND application_status_id = (
                SELECT application_status_id FROM project_role_applications_statuses_catalog
                WHERE application_status_name = ${ProjectRoleApplicationStatus.Pending.name}
              )
          """.update.run.void
        runDoobie(query)

      private def mapApplication(
        appId: ProjectRoleApplicationId,
        roleId: ProjectRoleId,
        uid: UserId,
        status: ProjectRoleApplicationStatus,
        description: SafeString[4, 256],
        createdAt: Instant
      ) =
        ProjectRoleApplication(
          applicationID = appId,
          studentID = uid,
          roleID = roleId,
          createdAt = createdAt,
          status = status,
          meta = ProjectRoleApplicationMeta(description)
        )

      private def statusFilter(status: Option[ProjectRoleApplicationStatus]): Fragment =
        status.fold(Fragment.empty)(s =>
          fr"AND s.application_status_name = ${s.name}"
        )

      override def findAsStudent(
        userId: UserId,
        status: Option[ProjectRoleApplicationStatus],
        offset: Int,
        limit: Int
      ): EitherT[F, RepositoryError, FindUserApplicationsResult] =
        val sf = statusFilter(status)
        val query: ConnectionIO[FindUserApplicationsResult] = for {
          total <- (fr"""
            SELECT COUNT(*)
            FROM project_role_applications a
            JOIN project_role_applications_statuses_catalog s
              ON a.application_status_id = s.application_status_id
            WHERE a.user_id = $userId
          """ ++ sf).query[Long].unique

          applications <- (fr"""
            SELECT a.application_id, a.role_id, a.user_id,
                   s.application_status_name, a.description, a.created_at
            FROM project_role_applications a
            JOIN project_role_applications_statuses_catalog s
              ON a.application_status_id = s.application_status_id
            WHERE a.user_id = $userId
          """ ++ sf ++ fr"ORDER BY a.created_at DESC LIMIT $limit OFFSET $offset")
            .query[(ProjectRoleApplicationId, ProjectRoleId, UserId, ProjectRoleApplicationStatus, SafeString[4, 256], Instant)]
            .map(mapApplication.tupled)
            .to[List]
        } yield FindUserApplicationsResult(applications, total, offset, limit)

        runDoobie(query)

      override def findProjectIdsByApplicant(userId: UserId, offset: Int, limit: Int): EitherT[F, RepositoryError, (List[ProjectId], Long)] =
        val query: ConnectionIO[(List[ProjectId], Long)] = for {
          total <- sql"""
            SELECT COUNT(DISTINCT pr.project_id)
            FROM project_role_applications a
            JOIN project_roles pr ON a.role_id = pr.role_id
            WHERE a.user_id = ${userId.value}
          """.query[Long].unique
          ids <- sql"""
            SELECT pr.project_id
            FROM project_role_applications a
            JOIN project_roles pr ON a.role_id = pr.role_id
            WHERE a.user_id = ${userId.value}
            GROUP BY pr.project_id
            ORDER BY MAX(a.created_at) DESC
            LIMIT $limit OFFSET $offset
          """.query[String].to[List].map(_.map(ProjectId.unsafe))
        } yield (ids, total)
        runDoobie(query)

      override def findAsOwner(
        ownerId: UserId,
        status: Option[ProjectRoleApplicationStatus],
        offset: Int,
        limit: Int
      ): EitherT[F, RepositoryError, FindUserApplicationsResult] =
        val sf = statusFilter(status)
        val query: ConnectionIO[FindUserApplicationsResult] = for {
          total <- (fr"""
            SELECT COUNT(*)
            FROM project_role_applications a
            JOIN project_role_applications_statuses_catalog s
              ON a.application_status_id = s.application_status_id
            JOIN project_roles pr ON a.role_id = pr.role_id
            JOIN projects p ON pr.project_id = p.project_id
            WHERE p.owner_id = $ownerId
          """ ++ sf).query[Long].unique

          applications <- (fr"""
            SELECT a.application_id, a.role_id, a.user_id,
                   s.application_status_name, a.description, a.created_at
            FROM project_role_applications a
            JOIN project_role_applications_statuses_catalog s
              ON a.application_status_id = s.application_status_id
            JOIN project_roles pr ON a.role_id = pr.role_id
            JOIN projects p ON pr.project_id = p.project_id
            WHERE p.owner_id = $ownerId
          """ ++ sf ++ fr"ORDER BY a.created_at DESC LIMIT $limit OFFSET $offset")
            .query[(ProjectRoleApplicationId, ProjectRoleId, UserId, ProjectRoleApplicationStatus, SafeString[4, 256], Instant)]
            .map(mapApplication.tupled)
            .to[List]
        } yield FindUserApplicationsResult(applications, total, offset, limit)

        runDoobie(query)
