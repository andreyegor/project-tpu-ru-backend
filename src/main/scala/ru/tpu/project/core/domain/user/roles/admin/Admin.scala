package ru.tpu.project.core.domain.user.roles.admin

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Control
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability.CanManageRoles
import ru.tpu.project.core.domain.user.roles.student.School

case class Admin(
  userId: UserId,
  schools: Set[School]
) extends Control:
  override val typeMeta = Admin

object Admin extends RoleObject:
  override val capabilities = Set(
    CanManageRoles
  )
  override val managedAutomatically = false
  override val name = "Admin"

  given Encoder[Admin] = deriveEncoder
  given Decoder[Admin] = deriveDecoder
