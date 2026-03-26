package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all._
import doobie._
import doobie.implicits._
import doobie.postgres.implicits._
import doobie.util.meta.Meta

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user._
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.default.Default
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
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
      val roleCapabilities = roleName match {
        case "Default" => Default.capabilities
        case "Student" => Student.capabilities
        case _ => Set.empty
      }
      acc ++ roleCapabilities
    } -- excluded

  def impl[F[_]: Async](xa: Transactor[F]): UserRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new UserRepository[F] {
      override def createOrUpdate(
        u: DtoUserUpdate
      ): EitherT[F, RepositoryError, Int] =
        runDoobie(sql"""
          INSERT INTO users (user_id, email, profile_picture, first_name, last_name, bio, skills, experience, excluded_capabilities)
          VALUES (
            ${u.userID.value},
            ${u.email.map(_.value.toString)},
            '',
            ${u.meta.flatMap(_.firstName).map(_.value)},
            ${u.meta.flatMap(_.lastName).map(_.value)},
            ${u.meta.flatMap(_.bio).map(_.value).getOrElse("")},
            ${u.meta.flatMap(_.skills).map(_.value).getOrElse("")},
            ${u.meta.flatMap(_.experience).map(_.value).getOrElse("")},
            ARRAY[]::text[]
          )
          ON CONFLICT (user_id) DO UPDATE SET
            email = COALESCE(EXCLUDED.email, users.email),
            first_name = COALESCE(EXCLUDED.first_name, users.first_name),
            last_name = COALESCE(EXCLUDED.last_name, users.last_name),
            bio = COALESCE(EXCLUDED.bio, users.bio),
            skills = COALESCE(EXCLUDED.skills, users.skills),
            experience = COALESCE(EXCLUDED.experience, users.experience),
            excluded_capabilities = users.excluded_capabilities
        """.update.run)

      override def find(u: UserId): EitherT[F, RepositoryError, Option[User]] =
        runDoobie(
          sql"""
            SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience
            FROM users
            WHERE user_id = ${u.value}
          """
            .query[
              (Int, String, Option[String], String, String, String, String, String)
            ]
            .option
            .flatMap {
              case Some(
                  (
                    userId,
                    email,
                    profilePic,
                    firstName,
                    lastName,
                    bio,
                    skills,
                    experience
                  )
                ) =>
                getUserCapabilities(UserId(userId)).map { capabilities =>
                  Some(
                    User(
                      UserId(userId),
                      Email.trust(email),
                      profilePic.map(pic => LimitedString.trust[0, 2047](pic)),
                      capabilities,
                      UserMeta(
                        LimitedString.trust[1, 255](firstName),
                        LimitedString.trust[1, 255](lastName),
                        SafeString.trust[0, 511](bio),
                        SafeString.trust[0, 255](skills),
                        SafeString.trust[0, 255](experience)
                      )
                    )
                  )
                }
              case None => Option.empty[User].pure[ConnectionIO]
            }
        )

      override def find(
        u: Set[UserId]
      ): EitherT[F, RepositoryError, Set[User]] =
        if u.isEmpty then EitherT.rightT(Set.empty)
        else
          runDoobie(
            sql"""
            SELECT user_id, email, profile_picture, first_name, last_name, bio, skills, experience
            FROM users
            WHERE user_id IN (${u.map(_.value).toList})
          """
              .query[
                (Int, String, Option[String], String, String, String, String, String)
              ]
              .to[List]
              .flatMap { users =>
                users
                  .traverse {
                    case (
                        userId,
                        email,
                        profilePic,
                        firstName,
                        lastName,
                        bio,
                        skills,
                        experience
                      ) =>
                      getUserCapabilities(UserId(userId)).map { capabilities =>
                        User(
                          UserId(userId),
                          Email.trust(email),
                          profilePic.map(pic => LimitedString.trust[0, 2047](pic)),
                          capabilities,
                          UserMeta(
                            LimitedString.trust[1, 255](firstName),
                            LimitedString.trust[1, 255](lastName),
                            SafeString.trust[0, 511](bio),
                            SafeString.trust[0, 255](skills),
                            SafeString.trust[0, 255](experience)
                          )
                        )
                      }
                  }
                  .map(_.toSet)
              }
          )

      override def createOrUpdateRole[R <: Role](
        r: Role
      ): EitherT[F, RepositoryError, Int] =
        r match {
          case default: Default =>
            runDoobie(sql"""
              INSERT INTO user_roles (user_id, role_id)
              VALUES (${default.userId.value}, (SELECT role_id FROM user_roles_catalog WHERE role_name = 'Default'))
              ON CONFLICT (user_id, role_id) DO NOTHING
            """.update.run)
          case student: Student =>
            runDoobie(sql"""
              INSERT INTO students (user_id, course_id, school_id, study_group)
              VALUES (
                ${student.userId.value},
                (SELECT course_id FROM user_student_courses_catalog WHERE course_name = ${student.course.name}),
                (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${student.school.name}),
                ${student.meta.group.value}
              )
              ON CONFLICT (user_id) DO UPDATE SET
                course_id = EXCLUDED.course_id,
                school_id = EXCLUDED.school_id,
                study_group = EXCLUDED.study_group
            """.update.run)
          case _ =>
            EitherT.leftT(RepositoryError.NotFound())
        }

      override def deleteRole[R <: Role](
        u: UserId
      ): EitherT[F, RepositoryError, Int] =
        runDoobie(sql"""
          DELETE FROM user_roles
          WHERE user_id = ${u.value}
        """.update.run)

      override def getRole[R <: Role](
        u: UserId
      ): EitherT[F, RepositoryError, R] =
        runDoobie(
          sql"""
            SELECT role_name FROM user_roles_catalog
            WHERE role_id IN (
              SELECT role_id FROM user_roles WHERE user_id = ${u.value}
            )
            LIMIT 1
          """
            .query[String]
            .option
            .flatMap {
              case Some("Default") =>
                Default(u).asInstanceOf[R].some.pure[ConnectionIO]
              case Some("Student") =>
                sql"""
                  SELECT c.course_name, s.school_name, st.study_group
                  FROM students st
                  JOIN user_student_courses_catalog c ON st.course_id = c.course_id
                  JOIN user_student_schools_catalog s ON st.school_id = s.school_id
                  WHERE st.user_id = ${u.value}
                """
                  .query[(String, String, String)]
                  .option
                  .map {
                    case Some((courseName, schoolName, group)) =>
                      Some(
                        Student(
                          u,
                          Course.values.find(_.name == courseName).get,
                          School.values.find(_.name == schoolName).get,
                          StudentMeta(LimitedString.trust[0, 63](group))
                        ).asInstanceOf[R]
                      )
                    case None => None
                  }
              case _ =>
                Option.empty[R].pure[ConnectionIO]
            }
        ).flatMap {
          case Some(role) => EitherT.rightT(role)
          case None => EitherT.leftT(RepositoryError.NotFound())
        }

      override def updateExcludedCapabilities(
        userId: UserId,
        excluded: Set[UserCapability]
      ): EitherT[F, RepositoryError, Int] =
        runDoobie(sql"""
          UPDATE users
          SET excluded_capabilities = ${excluded.toList}
          WHERE user_id = ${userId.value}
        """.update.run)

      private def getUserCapabilities(
        userId: UserId
      ): ConnectionIO[Set[UserCapability]] =
        for
          roles <- sql"""
            SELECT role_name FROM user_roles_catalog
            WHERE role_id IN (
              SELECT role_id FROM user_roles WHERE user_id = ${userId.value}
            )
          """.query[String].to[List]
          excluded <- getExcludedCapabilities(userId)
        yield combineCapabilities(roles, excluded)

      private def getExcludedCapabilities(
        userId: UserId
      ): ConnectionIO[Set[UserCapability]] =
        sql"""
          SELECT excluded_capabilities
          FROM users
          WHERE user_id = ${userId.value}
        """
          .query[List[UserCapability]]
          .option
          .map(_.map(_.toSet).getOrElse(Set.empty))

      override def findAllUserIds: EitherT[F, RepositoryError, List[UserId]] =
        runDoobie(
          sql"""
            SELECT user_id
            FROM users
            ORDER BY user_id
          """
            .query[Int]
            .to[List]
            .map(_.map(UserId(_)))
        )

      override def getStudent(userId: UserId): EitherT[F, RepositoryError, Option[Student]] =
        runDoobie(
          sql"""
      SELECT c.course_name, s.school_name, st.study_group
      FROM students st
      JOIN user_student_courses_catalog c ON st.course_id = c.course_id
      JOIN user_student_schools_catalog s ON st.school_id = s.school_id
      WHERE st.user_id = ${userId.value}
         """
            .query[(String, String, String)]
            .option
            .map {
              case Some((courseName, schoolName, group)) =>
                Some(
                  // TODO маппер?
                  Student(
                    userId,
                    Course.values.find(_.name == courseName).get,
                    School.values.find(_.name == schoolName).get,
                    StudentMeta(LimitedString.trust[0, 63](group))
                  )
                )
              case None => None
            }
        )

      override def getUserRoles(userId: UserId): EitherT[F, RepositoryError, Set[RoleName]] = runDoobie(
        sql"""
      SELECT c.role_name 
      FROM user_roles_catalog c
      JOIN user_roles ur ON c.role_id = ur.role_id
      WHERE ur.user_id = ${userId.value}
           """
          .query[RoleName]
          .to[Set]
      )
    }
