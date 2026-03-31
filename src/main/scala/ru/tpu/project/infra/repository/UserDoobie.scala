package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all._
import doobie._
import doobie.implicits._
import doobie.postgres.implicits.*

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.user._
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.default.Default
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.domain.user.roles.roop.Roop
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.core.domain.user.roles.teacher.Teacher
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

object UserDoobie:

  private given Meta[List[UserCapability]] =
    Meta[Array[String]]
      .imap(_.toList.map(UserCapability.valueOf))(
        _.map(_.toString).toArray
      )

  private[repository] def combineCapabilities(
    roleNames: List[String],
    excluded: Set[UserCapability]
  ): Set[UserCapability] =
    roleNames.foldLeft(Set.empty[UserCapability]) { case (acc, roleName) =>
      val roleCapabilities = roleName.toLowerCase match {
        case "default" => Default.capabilities
        case "student" => Student.capabilities
        case "Mentor" => Mentor.capabilities
        case "Teacher" => Teacher.capabilities
        case "Moderator" => Moderator.capabilities
        case "Curator" => Curator.capabilities
        case "Admin" => Admin.capabilities
        case "Roop" => Roop.capabilities
        case _ => Set.empty
      }
      acc ++ roleCapabilities
    } -- excluded

  def impl[F[_]: Async](xa: Transactor[F]): UserRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new UserRepository[F] {

      override def createOrUpdate(u: DtoUserUpdate): EitherT[F, RepositoryError, Int] = {
        val email = u.email.map(_.value)
        val profilePictureProvided = u.profilePicture.isDefined
        val profilePictureValue = u.profilePicture.flatten.map(_.value)
        val firstName = u.meta.flatMap(_.firstName).map(_.value)
        val lastName = u.meta.flatMap(_.lastName).map(_.value)
        val bio = u.meta.flatMap(_.bio).map(_.value)
        val skills = u.meta.flatMap(_.skills).map(_.value)
        val experience = u.meta.flatMap(_.experience).map(_.value)

        runDoobie(
          sql"""
            INSERT INTO users (
              user_id, email, profile_picture, first_name, last_name, bio, skills, experience
            ) 
            VALUES (
              ${u.userID.value}, 
              COALESCE($email, ''),
              CASE WHEN $profilePictureProvided THEN $profilePictureValue ELSE NULL END,
              COALESCE($firstName, ''),
              COALESCE($lastName, ''),
              COALESCE($bio, ''),
              COALESCE($skills, ''),
              COALESCE($experience, '')
            )
            ON CONFLICT (user_id) 
            DO UPDATE SET
              email = CASE WHEN $email IS NOT NULL THEN $email ELSE users.email END,
              profile_picture = CASE WHEN $profilePictureProvided THEN $profilePictureValue ELSE users.profile_picture END,
              first_name = CASE WHEN $firstName IS NOT NULL THEN $firstName ELSE users.first_name END,
              last_name = CASE WHEN $lastName IS NOT NULL THEN $lastName ELSE users.last_name END,
              bio = CASE WHEN $bio IS NOT NULL THEN $bio ELSE users.bio END,
              skills = CASE WHEN $skills IS NOT NULL THEN $skills ELSE users.skills END,
              experience = CASE WHEN $experience IS NOT NULL THEN $experience ELSE users.experience END
          """.update.run
        )
      }

      override def find(u: UserId): EitherT[F, RepositoryError, Option[User]] =
        runDoobie(
          sql"""
            SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience, excluded_capabilities
            FROM users
            WHERE user_id = ${u.value}
          """.query[(Int, String, Option[String], String, String, String, String, String, Array[String])].option
            .flatMap {
              case None => None.pure[ConnectionIO]
              case Some((userId, email, profilePic, firstName, lastName, bio, skills, experience, excludedCaps)) =>
                for {
                  roleNames <- sql"""
                    SELECT urc.role_name
                    FROM user_roles ur
                    JOIN user_roles_catalog urc ON ur.role_id = urc.role_id
                    WHERE ur.user_id = $userId
                  """.query[String].to[List]

                  roles <- buildRoles(userId, roleNames)
                } yield {
                  // Не очень мне по душе это конечно, но затаскивать капабилити полностью в бд тоже не хочу
                  val excludedSet = excludedCaps
                    .flatMap(cap =>
                      try Some(UserCapability.valueOf(cap))
                      catch { case _: Exception => None }
                    )
                    .toSet

                  val capabilities = combineCapabilities(roleNames, excludedSet)

                  val emailResult = Email.from(email).fold(
                    _ => Email.from("a@b.c").toOption.get,
                    identity
                  )
                  val profilePictureResult = profilePic.flatMap(pic =>
                    LimitedString.from[0, 2047](pic).toOption
                  )
                  val firstNameResult = LimitedString.from[1, 255](firstName).fold(
                    _ => LimitedString.trust[1, 255]("N"),
                    identity
                  )
                  val lastNameResult = LimitedString.from[1, 255](lastName).fold(
                    _ => LimitedString.trust[1, 255]("N"),
                    identity
                  )
                  val bioResult = SafeString.from[0, 511](bio).fold(
                    _ => SafeString.trust[0, 511](""),
                    identity
                  )
                  val skillsResult = SafeString.from[0, 255](skills).fold(
                    _ => SafeString.trust[0, 255](""),
                    identity
                  )
                  val experienceResult = SafeString.from[0, 255](experience).fold(
                    _ => SafeString.trust[0, 255](""),
                    identity
                  )

                  val user = User(
                    userId = UserId(userId),
                    email = emailResult,
                    profilePicture = profilePictureResult,
                    capabilities = capabilities,
                    roles = roles,
                    meta = UserMeta(
                      firstName = firstNameResult,
                      lastName = lastNameResult,
                      bio = bioResult,
                      skills = skillsResult,
                      experience = experienceResult
                    )
                  )
                  Some(user)
                }
            }
        )

      override def createOrUpdateRole[R <: Role](r: Role): EitherT[F, RepositoryError, Int] =
        runDoobie(
          for {
            roleId <- getRoleId(r)
            _ <- sql"""
              INSERT INTO user_roles (user_id, role_id)
              VALUES (${r.userId.value}, $roleId)
              ON CONFLICT (user_id, role_id) DO NOTHING
            """.update.run

            result <- handleRoleSpecificData(r, roleId)
          } yield result
        )

      override def deleteRole(r: Role): EitherT[F, RepositoryError, Int] =
        runDoobie(
          for {
            roleId <- getRoleId(r)
            _ <- deleteRoleSchools(r.userId, roleId)
            _ <- deleteRoleProjects(r.userId, roleId)
            _ <- r match {
              case _: Student =>
                sql"DELETE FROM user_student_details WHERE user_id = ${r.userId.value}".update.run
              case _ =>
                0.pure[ConnectionIO]
            }
            result <- sql"""
              DELETE FROM user_roles
              WHERE user_id = ${r.userId.value} AND role_id = $roleId
            """.update.run
          } yield result
        )

      override def updateExcludedCapabilities(
        userId: UserId,
        excluded: Set[UserCapability]
      ): EitherT[F, RepositoryError, Int] =
        runDoobie(
          sql"""
            UPDATE users
            SET excluded_capabilities = ${excluded.map(_.toString).toArray}::text[]
            WHERE user_id = ${userId.value}
          """.update.run
        )

      private def getRoleId(r: Role): ConnectionIO[Int] = {
        sql"""
          SELECT role_id FROM user_roles_catalog WHERE role_name = ${r.getClass.getSimpleName}
        """.query[Int].unique
      }

      private def deleteRoleSchools(userId: UserId, roleId: Int): ConnectionIO[Int] =
        sql"""
          DELETE FROM user_roles_schools
          WHERE user_id = ${userId.value} AND role_id = $roleId
        """.update.run

      private def deleteRoleProjects(userId: UserId, roleId: Int): ConnectionIO[Int] =
        sql"""
          DELETE FROM user_roles_projects
          WHERE user_id = ${userId.value} AND role_id = $roleId
        """.update.run

      private def handleRoleSpecificData(r: Role, roleId: Int): ConnectionIO[Int] =
        r match {
          case student: Student =>
            for {
              courseId <- sql"""
                SELECT course_id FROM courses_catalog WHERE course_name = ${student.course.name}
              """.query[Int].unique
              result <- sql"""
                INSERT INTO user_student_details (user_id, course_id, study_group)
                VALUES (${r.userId.value}, $courseId, ${student.meta.group.value})
                ON CONFLICT (user_id) DO UPDATE SET
                  course_id = $courseId,
                  study_group = ${student.meta.group.value}
              """.update.run
            } yield result

          case teacher: Teacher =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              _ <- deleteRoleProjects(r.userId, roleId)
              _ <- teacher.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield ()
              }
              result <- teacher.projects.toList.traverse { project =>
                sql"""
                  INSERT INTO user_roles_projects (user_id, role_id, project_id)
                  VALUES (${r.userId.value}, $roleId, ${project.value})
                  ON CONFLICT (user_id, role_id, project_id) DO NOTHING
                """.update.run
              }.map(_.sum)
            } yield result

          case mentor: Mentor =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              _ <- deleteRoleProjects(r.userId, roleId)
              _ <- mentor.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield ()
              }
              result <- mentor.projects.toList.traverse { project =>
                sql"""
                  INSERT INTO user_roles_projects (user_id, role_id, project_id)
                  VALUES (${r.userId.value}, $roleId, ${project.value})
                  ON CONFLICT (user_id, role_id, project_id) DO NOTHING
                """.update.run
              }.map(_.sum)
            } yield result

          case admin: Admin =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              result <- admin.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield 1
              }
            } yield result.sum

          case curator: Curator =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              result <- curator.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield 1
              }
            } yield result.sum

          case moderator: Moderator =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              result <- moderator.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield 1
              }
            } yield result.sum

          case roop: Roop =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              result <- roop.schools.toList.traverse { school =>
                for {
                  schoolId <- sql"""
                    SELECT school_id FROM schools_catalog WHERE school_name = ${school.name}
                  """.query[Int].unique
                  _ <- sql"""
                    INSERT INTO user_roles_schools (user_id, role_id, school_id)
                    VALUES (${r.userId.value}, $roleId, $schoolId)
                    ON CONFLICT (user_id, role_id, school_id) DO NOTHING
                  """.update.run
                } yield 1
              }
            } yield result.sum

          case _: Default =>
            1.pure[ConnectionIO]
        }

      private def buildRoles(userId: Int, roleNames: List[String]): ConnectionIO[Set[Role]] =
        for {
          studentOpt <-
            if (roleNames.contains("Student"))
              sql"""
                SELECT ud.study_group, cc.course_name
                FROM user_student_details ud
                JOIN courses_catalog cc ON ud.course_id = cc.course_id
                WHERE ud.user_id = $userId
                LIMIT 1
              """.query[(String, String)].option
            else
              None.pure[ConnectionIO]

          _ <-
            if (roleNames.contains("Student") && studentOpt.isEmpty)
              new Exception("Student role data not found").raiseError[ConnectionIO, Unit]
            else
              ().pure[ConnectionIO]

          schoolsRows <- sql"""
            SELECT urc.role_name, sc.school_name
            FROM user_roles_schools urs
            JOIN schools_catalog sc ON urs.school_id = sc.school_id
            JOIN user_roles_catalog urc ON urs.role_id = urc.role_id
            WHERE urs.user_id = $userId
          """.query[(String, String)].to[List]

          projectsRows <- sql"""
            SELECT urc.role_name, urp.project_id
            FROM user_roles_projects urp
            JOIN user_roles_catalog urc ON urp.role_id = urc.role_id
            WHERE urp.user_id = $userId
          """.query[(String, String)].to[List]
        } yield {
          val schoolsByRole: Map[String, List[String]] = schoolsRows.groupBy(_._1).map { case (k, v) => k -> v.map(_._2) }
          val projectsByRole: Map[String, List[String]] = projectsRows.groupBy(_._1).map { case (k, v) => k -> v.map(_._2) }

          val roles = roleNames.map {
            case "Student" =>
              val (group, courseName) = studentOpt.get
              val course = Course.values.find(_.name == courseName).getOrElse(Course.First)
              val school = School.BS
              val groupStr = LimitedString.from[0, 63](group).getOrElse(LimitedString.from[0, 63]("").toOption.get)
              Student(
                userId = UserId(userId),
                course = course,
                school = school,
                meta = StudentMeta(groupStr)
              ): Role

            case "Teacher" =>
              val schools = schoolsByRole.getOrElse("Teacher", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              val projects = projectsByRole.getOrElse("Teacher", Nil).map(ProjectId.unsafe).toSet
              Teacher(userId = UserId(userId), schools = schools, projects = projects): Role

            case "Mentor" =>
              val schools = schoolsByRole.getOrElse("Mentor", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              val projects = projectsByRole.getOrElse("Mentor", Nil).map(ProjectId.unsafe).toSet
              Mentor(userId = UserId(userId), schools = schools, projects = projects): Role

            case "Admin" =>
              val schools = schoolsByRole.getOrElse("Admin", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              Admin(userId = UserId(userId), schools = schools): Role

            case "Curator" =>
              val schools = schoolsByRole.getOrElse("Curator", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              Curator(userId = UserId(userId), schools = schools): Role

            case "Moderator" =>
              val schools = schoolsByRole.getOrElse("Moderator", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              Moderator(userId = UserId(userId), schools = schools): Role

            case "Roop" =>
              val schools = schoolsByRole.getOrElse("Roop", Nil).flatMap(name => School.values.find(_.name == name)).toSet
              Roop(userId = UserId(userId), schools = schools): Role

            case "Default" =>
              Default(userId = UserId(userId)): Role
          }

          roles.toSet
        }

      override def findCapabilities(u: UserId): EitherT[F, RepositoryError, Set[UserCapability]] = {
        val query: ConnectionIO[Set[UserCapability]] = for {
          roleNames <- sql"""
      SELECT rc.role_name
      FROM user_roles_catalog rc
      JOIN user_roles ur ON rc.role_id = ur.role_id
      WHERE ur.user_id = ${u.value}
    """.query[String].to[List]

          excludedOpt <- sql"""
      SELECT excluded_capabilities
      FROM users
      WHERE user_id = ${u.value}
    """.query[List[UserCapability]].option

          // Если не найдены - пустой сет
          excluded = excludedOpt.getOrElse(List.empty).toSet

        } yield combineCapabilities(roleNames, excluded)

        runDoobie(query)
      }
    }
