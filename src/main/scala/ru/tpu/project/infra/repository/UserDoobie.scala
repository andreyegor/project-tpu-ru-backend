package ru.tpu.project.infra.repository

import scala.reflect.ClassTag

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
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.user._
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.default.Default
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.core.domain.user.roles.moderator.Moderator
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.roop.Roop
import ru.tpu.project.core.domain.user.roles.mentor.Mentor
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
      val roleCapabilities = roleName match {
        case "Default" => Default.capabilities
        case "Student" => Student.capabilities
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
                      Set.empty[Role],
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
                      val uid = UserId(userId)
                      getUserCapabilities(uid).map { capabilities =>
                        User(
                          uid,
                          Email.trust(email),
                          profilePic.map(pic => LimitedString.trust[0, 2047](pic)),
                          capabilities,
                          Set.empty[Role],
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
            EitherT.rightT(0)
          case student: Student =>
            runDoobie(sql"""
              INSERT INTO user_roles_students (user_id, course_id, school_id, study_group)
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
          case moderator: Moderator =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_moderator (user_id)
                VALUES (${moderator.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_moderator_schools WHERE user_id = ${moderator.userId.value}
              """.update.run)
              result <- if moderator.schools.nonEmpty then
                val schoolFragments = moderator.schools.toList.map(school => 
                  sql"(${moderator.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_moderator_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case curator: Curator =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_curator (user_id)
                VALUES (${curator.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_curator_schools WHERE user_id = ${curator.userId.value}
              """.update.run)
              result <- if curator.schools.nonEmpty then
                val schoolFragments = curator.schools.toList.map(school => 
                  sql"(${curator.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_curator_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case admin: Admin =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_admin (user_id)
                VALUES (${admin.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_admin_schools WHERE user_id = ${admin.userId.value}
              """.update.run)
              result <- if admin.schools.nonEmpty then
                val schoolFragments = admin.schools.toList.map(school => 
                  sql"(${admin.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_admin_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case roop: Roop =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_roop (user_id)
                VALUES (${roop.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_roop_schools WHERE user_id = ${roop.userId.value}
              """.update.run)
              result <- if roop.schools.nonEmpty then
                val schoolFragments = roop.schools.toList.map(school => 
                  sql"(${roop.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_roop_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case mentor: Mentor =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_mentor (user_id)
                VALUES (${mentor.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_mentor_schools WHERE user_id = ${mentor.userId.value}
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_mentor_projects WHERE user_id = ${mentor.userId.value}
              """.update.run)
              _ <- if mentor.schools.nonEmpty then
                val schoolFragments = mentor.schools.toList.map(school => 
                  sql"(${mentor.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_mentor_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
              result <- if mentor.projects.nonEmpty then
                runDoobie(
                  (sql"INSERT INTO user_mentor_projects (user_id, project_id) VALUES " ++
                    mentor.projects.toList.map(p => 
                      sql"(${mentor.userId.value}, ${(p: Any).asInstanceOf[String]})"
                    ).intercalate(sql",")).update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case teacher: Teacher =>
            for
              _ <- runDoobie(sql"""
                INSERT INTO user_roles_teacher (user_id)
                VALUES (${teacher.userId.value})
                ON CONFLICT (user_id) DO NOTHING
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_teacher_schools WHERE user_id = ${teacher.userId.value}
              """.update.run)
              _ <- runDoobie(sql"""
                DELETE FROM user_teacher_projects WHERE user_id = ${teacher.userId.value}
              """.update.run)
              _ <- if teacher.schools.nonEmpty then
                val schoolFragments = teacher.schools.toList.map(school => 
                  sql"(${teacher.userId.value}, (SELECT school_id FROM user_student_schools_catalog WHERE school_name = ${school.name}))"
                )
                runDoobie(
                  sql"INSERT INTO user_teacher_schools (user_id, school_id) VALUES ${schoolFragments.intercalate(fr",")}"
                    .update.run
                )
              else
                EitherT.rightT(0)
              result <- if teacher.projects.nonEmpty then
                runDoobie(
                  (sql"INSERT INTO user_teacher_projects (user_id, project_id) VALUES " ++
                    teacher.projects.toList.map(p => 
                      sql"(${teacher.userId.value}, ${(p: Any).asInstanceOf[String]})"
                    ).intercalate(sql",")).update.run
                )
              else
                EitherT.rightT(0)
            yield result
          case _ =>
            EitherT.leftT(RepositoryError.NotFound())
        }

      override def deleteRole(
        r: Role
      ): EitherT[F, RepositoryError, Int] =
        r match {
          case default: Default =>
            EitherT.rightT(0)
          case student: Student =>
            runDoobie(sql"""DELETE FROM user_roles_students WHERE user_id = ${student.userId.value}""".update.run)
          case mentor: Mentor =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_mentor_projects WHERE user_id = ${mentor.userId.value}""".update.run)
              _ <- runDoobie(sql"""DELETE FROM user_mentor_schools WHERE user_id = ${mentor.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_mentor WHERE user_id = ${mentor.userId.value}""".update.run)
            yield result
          case teacher: Teacher =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_teacher_projects WHERE user_id = ${teacher.userId.value}""".update.run)
              _ <- runDoobie(sql"""DELETE FROM user_teacher_schools WHERE user_id = ${teacher.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_teacher WHERE user_id = ${teacher.userId.value}""".update.run)
            yield result
          case moderator: Moderator =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_moderator_schools WHERE user_id = ${moderator.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_moderator WHERE user_id = ${moderator.userId.value}""".update.run)
            yield result
          case curator: Curator =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_curator_schools WHERE user_id = ${curator.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_curator WHERE user_id = ${curator.userId.value}""".update.run)
            yield result
          case admin: Admin =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_admin_schools WHERE user_id = ${admin.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_admin WHERE user_id = ${admin.userId.value}""".update.run)
            yield result
          case roop: Roop =>
            for
              _ <- runDoobie(sql"""DELETE FROM user_roop_schools WHERE user_id = ${roop.userId.value}""".update.run)
              result <- runDoobie(sql"""DELETE FROM user_roles_roop WHERE user_id = ${roop.userId.value}""".update.run)
            yield result
          case _ =>
            EitherT.leftT(RepositoryError.NotFound())
        }

      override def getRoles(
        u: UserId
      ): EitherT[F, RepositoryError, Set[Role]] =
        runDoobie(
          for
            isStudent <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_students WHERE user_id = ${u.value})""".query[Boolean].unique
            isModerator <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_moderator WHERE user_id = ${u.value})""".query[Boolean].unique
            isCurator <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_curator WHERE user_id = ${u.value})""".query[Boolean].unique
            isAdmin <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_admin WHERE user_id = ${u.value})""".query[Boolean].unique
            isRoop <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_roop WHERE user_id = ${u.value})""".query[Boolean].unique
            isMentor <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_mentor WHERE user_id = ${u.value})""".query[Boolean].unique
            isTeacher <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_teacher WHERE user_id = ${u.value})""".query[Boolean].unique
            roles <- for
              students <- if isStudent then
                sql"""
                  SELECT c.course_name, s.school_name, st.study_group
                  FROM user_roles_students st
                  JOIN user_student_courses_catalog c ON st.course_id = c.course_id
                  JOIN user_student_schools_catalog s ON st.school_id = s.school_id
                  WHERE st.user_id = ${u.value}
                """
                  .query[(String, String, String)]
                  .option
              else
                None.pure[ConnectionIO]
              moderators <- if isModerator then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_moderator_schools ums
                  JOIN user_student_schools_catalog s ON ums.school_id = s.school_id
                  WHERE ums.user_id = ${u.value}
                """
                  .query[(Int, String)]
                  .to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              curators <- if isCurator then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_curator_schools ucs
                  JOIN user_student_schools_catalog s ON ucs.school_id = s.school_id
                  WHERE ucs.user_id = ${u.value}
                """
                  .query[(Int, String)]
                  .to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              admins <- if isAdmin then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_admin_schools uas
                  JOIN user_student_schools_catalog s ON uas.school_id = s.school_id
                  WHERE uas.user_id = ${u.value}
                """
                  .query[(Int, String)]
                  .to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              roops <- if isRoop then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_roop_schools urs
                  JOIN user_student_schools_catalog s ON urs.school_id = s.school_id
                  WHERE urs.user_id = ${u.value}
                """
                  .query[(Int, String)]
                  .to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              mentorSchools <- if isMentor then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_mentor_schools ums
                  JOIN user_student_schools_catalog s ON ums.school_id = s.school_id
                  WHERE ums.user_id = ${u.value}
                """.query[(Int, String)].to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              mentorProjects <- if isMentor then
                sql"""
                  SELECT project_id FROM user_mentor_projects
                  WHERE user_id = ${u.value}
                """.query[String].to[List]
              else
                List.empty[String].pure[ConnectionIO]
              teacherSchools <- if isTeacher then
                sql"""
                  SELECT s.school_id, s.school_name
                  FROM user_teacher_schools uts
                  JOIN user_student_schools_catalog s ON uts.school_id = s.school_id
                  WHERE uts.user_id = ${u.value}
                """.query[(Int, String)].to[List]
              else
                List.empty[Tuple2[Int, String]].pure[ConnectionIO]
              teacherProjects <- if isTeacher then
                sql"""
                  SELECT project_id FROM user_teacher_projects
                  WHERE user_id = ${u.value}
                """.query[String].to[List]
              else
                List.empty[String].pure[ConnectionIO]
            yield Set.from(List(
              students.map { case (courseName, schoolName, group) =>
                Student(
                  u,
                  Course.values.find(_.name == courseName).get,
                  School.values.find(_.name == schoolName).get,
                  StudentMeta(LimitedString.trust[0, 63](group))
                ).asInstanceOf[Role]
              },
              if isModerator then
                Some(Moderator(
                  u,
                  moderators.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet
                ).asInstanceOf[Role])
              else None,
              if isCurator then
                Some(Curator(
                  u,
                  curators.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet
                ).asInstanceOf[Role])
              else None,
              if isAdmin then
                Some(Admin(
                  u,
                  admins.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet
                ).asInstanceOf[Role])
              else None,
              if isRoop then
                Some(Roop(
                  u,
                  roops.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet
                ).asInstanceOf[Role])
              else None,
              if isMentor then
                Some(Mentor(
                  u,
                  mentorSchools.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet,
                  mentorProjects.map(s => ProjectId.unsafe(s)).toSet
                ).asInstanceOf[Role])
              else None,
              if isTeacher then
                Some(Teacher(
                  u,
                  teacherSchools.map { case (_, name) =>
                    School.values.find(_.name == name).get
                  }.toSet,
                  teacherProjects.map(s => ProjectId.unsafe(s)).toSet
                ).asInstanceOf[Role])
              else None
            ).flatten)
          yield roles
        )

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
          isStudent <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_students WHERE user_id = ${userId.value})""".query[Boolean].unique
          isModerator <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_moderator WHERE user_id = ${userId.value})""".query[Boolean].unique
          isCurator <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_curator WHERE user_id = ${userId.value})""".query[Boolean].unique
          isAdmin <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_admin WHERE user_id = ${userId.value})""".query[Boolean].unique
          isRoop <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_roop WHERE user_id = ${userId.value})""".query[Boolean].unique
          isMentor <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_mentor WHERE user_id = ${userId.value})""".query[Boolean].unique
          isTeacher <- sql"""SELECT EXISTS(SELECT 1 FROM user_roles_teacher WHERE user_id = ${userId.value})""".query[Boolean].unique
          excluded <- getExcludedCapabilities(userId)
          roles = List(
            if isStudent then "Student" else "",
            if isModerator then "Moderator" else "",
            if isCurator then "Curator" else "",
            if isAdmin then "Admin" else "",
            if isRoop then "Roop" else "",
            if isMentor then "Mentor" else "",
            if isTeacher then "Teacher" else ""
          ).filter(_.nonEmpty)
          hasNoRoles = roles.isEmpty
          rolesWithDefault = if hasNoRoles then List("Default") else roles
        yield combineCapabilities(rolesWithDefault, excluded)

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
            FROM user_roles_students st
            JOIN user_student_courses_catalog c ON st.course_id = c.course_id
            JOIN user_student_schools_catalog s ON st.school_id = s.school_id
            WHERE st.user_id = ${userId.value}
          """
            .query[(String, String, String)]
            .option
            .map {
              case Some((courseName, schoolName, group)) =>
                Some(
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
    }
