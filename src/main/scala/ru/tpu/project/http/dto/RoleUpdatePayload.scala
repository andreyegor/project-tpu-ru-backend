package ru.tpu.project.http.dto

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import ru.tpu.project.core.domain.user.roles.student.{Course, School, StudentMeta}
import ru.tpu.project.http.dto.RoleUpdatePayload.{EmptyPayload, SchoolsPayload, StudentDataPayload}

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
