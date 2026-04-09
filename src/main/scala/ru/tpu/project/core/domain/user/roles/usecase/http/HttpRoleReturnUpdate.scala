package ru.tpu.project.core.domain.user.roles.usecase.http

import io.circe.derivation.Configuration
import io.circe.derivation.ConfiguredDecoder
import io.scalaland.chimney.dsl._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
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

sealed trait HttpRoleReturnUpdate:
  def role: RoleObject
  def toRole(userId: UserId): Role

object HttpRoleReturnUpdate:
  given Configuration = Configuration.default

  case class AdminUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Admin
    override def toRole(userId: UserId): Role =
      this.into[Admin]
        .withFieldConst(_.userId, userId)
        .transform

  case class CuratorUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Curator
    override def toRole(userId: UserId): Role =
      this.into[Curator]
        .withFieldConst(_.userId, userId)
        .transform

  case class DefaultUseCase() extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Default
    override def toRole(userId: UserId): Role =
      this.into[Default]
        .withFieldConst(_.userId, userId)
        .transform

  case class MentorUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Mentor
    override def toRole(userId: UserId): Role =
      this.into[Mentor]
        .withFieldConst(_.userId, userId)
        .transform

  case class ModeratorUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Moderator
    override def toRole(userId: UserId): Role =
      this.into[Moderator]
        .withFieldConst(_.userId, userId)
        .transform

  case class RoopUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Roop
    override def toRole(userId: UserId): Role =
      this.into[Roop]
        .withFieldConst(_.userId, userId)
        .transform

  case class StudentUseCase(course: Course, school: School, meta: StudentMeta) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Student
    override def toRole(userId: UserId): Role =
      this.into[Student]
        .withFieldConst(_.userId, userId)
        .transform

  case class TeacherUseCase(schools: Set[School]) extends HttpRoleReturnUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Teacher
    override def toRole(userId: UserId): Role =
      this.into[Teacher]
        .withFieldConst(_.userId, userId)
        .transform
