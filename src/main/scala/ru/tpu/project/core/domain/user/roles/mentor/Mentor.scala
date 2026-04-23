package ru.tpu.project.core.domain.user.roles.mentor

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject

case class Mentor(
  userId: UserId
) extends Role:
  override val typeMeta = Mentor

object Mentor extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  override val name = "Mentor"
  given Encoder[Mentor] = deriveEncoder
  given Decoder[Mentor] = deriveDecoder
