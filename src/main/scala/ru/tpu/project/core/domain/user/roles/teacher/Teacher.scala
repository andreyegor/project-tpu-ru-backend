package ru.tpu.project.core.domain.user.roles.teacher

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.Supervisor
import ru.tpu.project.core.domain.user.roles.student.School

case class Teacher(
  userId: UserId,
  schools: Set[School]
) extends Supervisor:
  override val typeMeta = Teacher

object Teacher extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  override val name = "Teacher"
  given Encoder[Teacher] = deriveEncoder
  given Decoder[Teacher] = deriveDecoder
