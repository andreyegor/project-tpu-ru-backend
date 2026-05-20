package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.data.NonEmptyList
import cats.effect.Async
import cats.syntax.all._
import doobie._
import doobie.implicits._
import doobie.postgres.implicits._

import ru.tpu.project.core.algebra.repository.user._
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user._
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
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

  private[repository] def combineCapabilities(
    roleNames: List[String],
    excluded: Set[UserCapability]
  ): Set[UserCapability] =
    roleNames.foldLeft(Set.empty[UserCapability]) { case (acc, roleName) =>
      val roleCapabilities = roleName match
        case "Default" => Default.capabilities
        case "Student" => Student.capabilities
        case "Mentor" => Mentor.capabilities
        case "Teacher" => Teacher.capabilities
        case "Moderator" => Moderator.capabilities
        case "Curator" => Curator.capabilities
        case "Admin" => Admin.capabilities
        case "Roop" => Roop.capabilities
        case _ => Set.empty
      acc ++ roleCapabilities
    } -- excluded

  def impl[F[_]: Async](xa: Transactor[F]): UserRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new UserRepository[F]:

      private type UserRow = (Int, String, Option[String], String, String, String, String, String, Array[String])

      private def loadUsersBatch(rows: List[UserRow]): ConnectionIO[List[User]] =
        if rows.isEmpty then List.empty.pure[ConnectionIO]
        else
          val userIds = rows.map(_._1)
          val nel = NonEmptyList.fromListUnsafe(userIds)
          for {
            rolesByUser <- (fr"""
              SELECT ur.user_id, urc.role_name
              FROM user_roles ur
              JOIN user_roles_catalog urc ON ur.role_id = urc.role_id
              WHERE """ ++ Fragments.in(fr"ur.user_id", nel))
              .query[(Int, String)]
              .to[List]
              .map(_.groupMap(_._1)(_._2))

            studentDetailsByUser <- (fr"""
              SELECT ud.user_id, ud.study_group, cc.course_name
              FROM user_student_details ud
              JOIN courses_catalog cc ON ud.course_id = cc.course_id
              WHERE """ ++ Fragments.in(fr"ud.user_id", nel))
              .query[(Int, String, String)]
              .to[List]
              .map(_.groupMap(_._1)(r => (r._2, r._3)))

            studentSchoolByUser <- (fr"""
              SELECT urs.user_id, sc.school_name
              FROM user_roles_schools urs
              JOIN schools_catalog sc ON urs.school_id = sc.school_id
              JOIN user_roles_catalog urc ON urs.role_id = urc.role_id
              WHERE urc.role_name = 'Student'
              AND """ ++ Fragments.in(fr"urs.user_id", nel))
              .query[(Int, String)]
              .to[List]
              .map(_.toMap)

          } yield
            rows.map { row =>
              val (userId, email, profilePic, firstName, lastName, bio, skills, experience, excludedCaps) = row
              val roleNames = rolesByUser.getOrElse(userId, List.empty)

              val excludedSet = excludedCaps
                .flatMap(cap =>
                  try Some(UserCapability.valueOf(cap))
                  catch { case _: Exception => None }
                )
                .toSet

              val capabilities = combineCapabilities(roleNames, excludedSet)

              val roles: Set[Role] = roleNames.flatMap {
                case Student.name =>
                  for {
                    (group, courseName) <- studentDetailsByUser.getOrElse(userId, List.empty).headOption
                    schoolName <- studentSchoolByUser.get(userId)
                    course = Course.values.find(_.name == courseName).getOrElse(Course.First)
                    school = School.values.find(_.name == schoolName).getOrElse(School.BS)
                    groupStr = LimitedString.from[0, 63](group).getOrElse(LimitedString.from[0, 63]("").toOption.get)
                  } yield Student(UserId(userId), course, school, StudentMeta(groupStr)): Role
                case Teacher.name => Some(Teacher(UserId(userId)): Role)
                case Mentor.name => Some(Mentor(UserId(userId)): Role)
                case Admin.name => Some(Admin(UserId(userId)): Role)
                case Curator.name => Some(Curator(UserId(userId)): Role)
                case Moderator.name => Some(Moderator(UserId(userId)): Role)
                case Roop.name => Some(Roop(UserId(userId)): Role)
                case Default.name => Some(Default(UserId(userId)): Role)
                case _ => None
              }.toSet

              User(
                userId = UserId(userId),
                email = Email.from(email).fold(_ => Email.from("corrupted@b.c").toOption.get, identity),
                profilePicture = profilePic.flatMap(p => LimitedString.from[0, 2047](p).toOption),
                capabilities = capabilities,
                roles = roles,
                meta = UserMeta(
                  firstName = LimitedString.from[1, 255](firstName).fold(_ => LimitedString.trust[1, 255]("Corrupted"), identity),
                  lastName = LimitedString.from[1, 255](lastName).fold(_ => LimitedString.trust[1, 255]("Corrupted"), identity),
                  bio = SafeString.from[0, 511](bio).fold(_ => SafeString.trust[0, 511](""), identity),
                  skills = SafeString.from[0, 255](skills).fold(_ => SafeString.trust[0, 255](""), identity),
                  experience = SafeString.from[0, 255](experience).fold(_ => SafeString.trust[0, 255](""), identity)
                )
              )
            }

      private def loadUserById(userId: Int): ConnectionIO[Option[User]] =
        sql"""
          SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience, excluded_capabilities
          FROM users
          WHERE user_id = $userId
        """.query[UserRow].option.flatMap:
          case None => None.pure[ConnectionIO]
          case Some(row) => loadUsersBatch(List(row)).map(l => Some(l.head))

      override def createOrUpdate(u: DtoUserUpdate): EitherT[F, RepositoryError, Int] =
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

      override def find(u: UserId): EitherT[F, RepositoryError, Option[User]] =
        runDoobie(loadUserById(u.value))

      override def find(query: String, offset: Int, limit: Int): EitherT[F, RepositoryError, FindUserPayload] =
        val normalizedQuery = query.trim
        val userRowsAndTotal: ConnectionIO[FindUserPayload] =
          if normalizedQuery.isEmpty then
            for
              total <- sql"""
                SELECT COUNT(*) FROM users
              """.query[Int].unique
              rows <- sql"""
                SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience, excluded_capabilities
                FROM users
                ORDER BY user_id
                LIMIT $limit
                OFFSET $offset
              """.query[UserRow].to[List]
              users <- loadUsersBatch(rows)
            yield FindUserPayload(users, total, offset, limit)
          else
            for
              _ <- sql"SET LOCAL pg_trgm.word_similarity_threshold = 0.2".update.run
              total <- sql"""
                SELECT COUNT(*) FROM users
                WHERE lower($normalizedQuery) <% lower(email || ' ' || first_name || ' ' || last_name)
              """.query[Int].unique
              rows <- sql"""
                SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience, excluded_capabilities
                FROM users
                WHERE lower($normalizedQuery) <% lower(email || ' ' || first_name || ' ' || last_name)
                ORDER BY word_similarity(
                  lower($normalizedQuery),
                  lower(email || ' ' || first_name || ' ' || last_name)
                ) DESC, user_id
                LIMIT $limit
                OFFSET $offset
              """.query[UserRow].to[List]
              users <- loadUsersBatch(rows)
            yield FindUserPayload(users, total, offset, limit)

        runDoobie(userRowsAndTotal)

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

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[F, RepositoryError, Int] =
        val query: ConnectionIO[Int] = for {
          roleIdOpt <- sql"""
            SELECT role_id FROM user_roles_catalog WHERE role_name = ${roleObject.name}
          """.query[Int].option

          result <- roleIdOpt match
            case Some(roleId) =>
              for {
                _ <- deleteRoleSchools(userId, roleId)
                _ <- deleteRoleProjects(userId, roleId)

                _ <- if (roleObject == Student)
                  sql"DELETE FROM user_student_details WHERE user_id = ${userId.value}".update.run
                else
                  0.pure[ConnectionIO]

                deletedCount <- sql"""
                  DELETE FROM user_roles
                  WHERE user_id = ${userId.value} AND role_id = $roleId
                """.update.run

              } yield deletedCount
            case None =>
              0.pure[ConnectionIO]
        } yield result

        runDoobie(query)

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

      private def getRoleId(r: Role): ConnectionIO[Int] =
        sql"""
          SELECT role_id FROM user_roles_catalog WHERE role_name = ${r.getClass.getSimpleName}
        """.query[Int].unique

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
        r match
          case student: Student =>
            for {
              _ <- deleteRoleSchools(r.userId, roleId)
              schoolId <- sql"""
                SELECT school_id FROM schools_catalog WHERE school_name = ${student.school.name}
              """.query[Int].unique
              courseId <- sql"""
                SELECT course_id FROM courses_catalog WHERE course_name = ${student.course.name}
              """.query[Int].unique
              _ <- sql"""
                INSERT INTO user_roles_schools (user_id, role_id, school_id)
                VALUES (${r.userId.value}, $roleId, $schoolId)
                ON CONFLICT (user_id, role_id, school_id) DO NOTHING
              """.update.run
              result <- sql"""
                INSERT INTO user_student_details (user_id, course_id, study_group)
                VALUES (${r.userId.value}, $courseId, ${student.meta.group.value})
                ON CONFLICT (user_id) DO UPDATE SET
                  course_id = $courseId,
                  study_group = ${student.meta.group.value}
              """.update.run
            } yield result

          case _: Default =>
            1.pure[ConnectionIO]

      override def findCapabilities(u: UserId): EitherT[F, RepositoryError, Set[UserCapability]] =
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
          excluded = excludedOpt.getOrElse(List.empty).toSet
        } yield combineCapabilities(roleNames, excluded)

        runDoobie(query)
