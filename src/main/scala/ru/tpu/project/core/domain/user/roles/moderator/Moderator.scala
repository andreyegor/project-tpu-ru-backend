package ru.tpu.project.core.domain.user.roles.moderator

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Control
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.student.School

case class Moderator(
  userId: UserId,
  schools: Set[School]
) extends Control:
  override val typeMeta = Moderator

object Moderator extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  override val name = "Moderator"
  given Encoder[Moderator] = deriveEncoder
  given Decoder[Moderator] = deriveDecoder
