package ru.tpu.project.core.domain.user.roles.roop

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Control
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.student.School

case class Roop(
  userId: UserId,
  schools: Set[School]
) extends Control:
  override val typeMeta = Roop

object Roop extends RoleObject:
  override val capabilities = Set()
  override val managedAutomatically = false
  override val name = "Roop"
  given Encoder[Roop] = deriveEncoder
  given Decoder[Roop] = deriveDecoder
