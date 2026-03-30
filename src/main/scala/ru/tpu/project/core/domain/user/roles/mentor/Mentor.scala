package ru.tpu.project.core.domain.user.roles.mentor

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.Supervisor
import ru.tpu.project.core.domain.user.roles.student.School

case class Mentor(
  userId: UserId,
  schools: Set[School]
) extends Supervisor

object Mentor extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  given Encoder[Mentor] = deriveEncoder
  given Decoder[Mentor] = deriveDecoder
