package ru.tpu.project.core.service.user

import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.derivation.ConfiguredDecoder
import io.circe.generic.semiauto.deriveEncoder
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

sealed trait RoleResponceUpdate:
  def role: RoleObject
  def toRole(userId: UserId): Role

object RoleResponceUpdate:
  given Configuration = Configuration.default

  given Encoder[AdminUseCase] = deriveEncoder
  given Encoder[CuratorUseCase] = deriveEncoder
  given Encoder[DefaultUseCase] = deriveEncoder
  given Encoder[MentorUseCase] = deriveEncoder
  given Encoder[ModeratorUseCase] = deriveEncoder
  given Encoder[RoopUseCase] = deriveEncoder
  given Encoder[StudentUseCase] = deriveEncoder
  given Encoder[TeacherUseCase] = deriveEncoder

  given Encoder[RoleResponceUpdate] = Encoder.instance:
    case role: AdminUseCase => summon[Encoder[AdminUseCase]].apply(role)
    case role: CuratorUseCase => summon[Encoder[CuratorUseCase]].apply(role)
    case role: DefaultUseCase => summon[Encoder[DefaultUseCase]].apply(role)
    case role: MentorUseCase => summon[Encoder[MentorUseCase]].apply(role)
    case role: ModeratorUseCase => summon[Encoder[ModeratorUseCase]].apply(role)
    case role: RoopUseCase => summon[Encoder[RoopUseCase]].apply(role)
    case role: StudentUseCase => summon[Encoder[StudentUseCase]].apply(role)
    case role: TeacherUseCase => summon[Encoder[TeacherUseCase]].apply(role)

  given Decoder[RoleResponceUpdate] =
    summon[Decoder[AdminUseCase]].map(identity[RoleResponceUpdate])
      .or(summon[Decoder[CuratorUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[DefaultUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[MentorUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[ModeratorUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[RoopUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[StudentUseCase]].map(identity[RoleResponceUpdate]))
      .or(summon[Decoder[TeacherUseCase]].map(identity[RoleResponceUpdate]))

  def fromRole(role: Role): RoleResponceUpdate =
    role match
      case r: Admin =>
        r.into[AdminUseCase].transform
      case r: Curator =>
        r.into[CuratorUseCase].transform
      case r: Default =>
        r.into[DefaultUseCase].transform
      case r: Mentor =>
        r.into[MentorUseCase].transform
      case r: Moderator =>
        r.into[ModeratorUseCase].transform
      case r: Roop =>
        r.into[RoopUseCase].transform
      case r: Student =>
        r.into[StudentUseCase].transform
      case r: Teacher =>
        r.into[TeacherUseCase].transform

  case class AdminUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Admin
    override def toRole(userId: UserId): Role =
      this.into[Admin]
        .withFieldConst(_.userId, userId)
        .transform

  case class CuratorUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Curator
    override def toRole(userId: UserId): Role =
      this.into[Curator]
        .withFieldConst(_.userId, userId)
        .transform

  case class DefaultUseCase() extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Default
    override def toRole(userId: UserId): Role =
      this.into[Default]
        .withFieldConst(_.userId, userId)
        .transform

  case class MentorUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Mentor
    override def toRole(userId: UserId): Role =
      this.into[Mentor]
        .withFieldConst(_.userId, userId)
        .transform

  case class ModeratorUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Moderator
    override def toRole(userId: UserId): Role =
      this.into[Moderator]
        .withFieldConst(_.userId, userId)
        .transform

  case class RoopUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Roop
    override def toRole(userId: UserId): Role =
      this.into[Roop]
        .withFieldConst(_.userId, userId)
        .transform

  case class StudentUseCase(course: Course, school: School, meta: StudentMeta) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Student
    override def toRole(userId: UserId): Role =
      this.into[Student]
        .withFieldConst(_.userId, userId)
        .transform

  case class TeacherUseCase(schools: Set[School]) extends RoleResponceUpdate derives ConfiguredDecoder:
    override val role: RoleObject = Teacher
    override def toRole(userId: UserId): Role =
      this.into[Teacher]
        .withFieldConst(_.userId, userId)
        .transform
