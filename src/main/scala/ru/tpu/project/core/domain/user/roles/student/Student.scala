package ru.tpu.project.core.domain.user.roles.student

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.uniapi.ApiStudentData
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles._

case class Student(
  userId: UserId,
  course: Course,
  school: School,
  meta: StudentMeta
) extends Role:
  val capabilities = Student.capabilities

object Student extends Role:
  val capabilities: Set[UserCapability] = Set(
    UserCapability.CanReadStudentData,
    UserCapability.CanApplyOnProjectRoles
  )
  def fromApiStudentData(
    userId: UserId,
    apiStudentData: ApiStudentData
  ): Student =
    Student(
      userId,
      apiStudentData.course,
      apiStudentData.school,
      StudentMeta(
        apiStudentData.group
      )
    )
  given Encoder[Student] = deriveEncoder[Student]
  given Decoder[Student] = deriveDecoder[Student]
