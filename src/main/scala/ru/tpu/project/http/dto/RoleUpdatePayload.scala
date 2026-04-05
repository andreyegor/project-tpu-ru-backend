package ru.tpu.project.http.dto

import io.circe.Decoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.roles.student.School
case class RoleUpdatePayload(schools: Option[Set[School]] = None)

object RoleUpdatePayload:
  given Decoder[RoleUpdatePayload] = deriveDecoder
