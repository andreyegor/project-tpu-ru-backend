package ru.tpu.project.http.dto

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder

import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.http.dto.RoleUpdatePayload.EmptyPayload
import ru.tpu.project.http.dto.RoleUpdatePayload.SchoolsPayload
import ru.tpu.project.http.dto.RoleUpdatePayload.StudentDataPayload

sealed trait RoleUpdatePayload

object RoleUpdatePayload:
  // Для ролей, которым нужны школы
  case class SchoolsPayload(schools: Set[School]) extends RoleUpdatePayload

  // Для ролей, которым ничего не нужно
  case class EmptyPayload() extends RoleUpdatePayload
  // Для роли Студент
  case class StudentDataPayload(course: Course, school: School, meta: StudentMeta) extends RoleUpdatePayload

given Decoder[SchoolsPayload] = deriveDecoder
given Decoder[EmptyPayload] = deriveDecoder
given Decoder[StudentDataPayload] = deriveDecoder
