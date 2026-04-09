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
) extends Supervisor:
  override val typeMeta = Mentor

object Mentor extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  override val name = "Mentor"
  given Encoder[Mentor] = deriveEncoder
  given Decoder[Mentor] = deriveDecoder
