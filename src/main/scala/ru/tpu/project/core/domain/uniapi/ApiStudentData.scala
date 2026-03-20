package ru.tpu.project.core.domain.uniapi

import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

case class ApiStudentData(
  course: Course,
  school: School,
  group: LimitedString[0, 63]
)

object ApiStudentData:
  given Encoder[ApiStudentData] = deriveEncoder[ApiStudentData]
  given Decoder[ApiStudentData] = deriveDecoder[ApiStudentData]
