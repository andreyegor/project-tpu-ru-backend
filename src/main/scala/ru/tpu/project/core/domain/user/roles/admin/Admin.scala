package ru.tpu.project.core.domain.user.roles.admin

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*

import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability.CanCreateProjects
import ru.tpu.project.core.domain.user.roles.UserCapability.CanEditSkills
import ru.tpu.project.core.domain.user.roles.UserCapability.CanManagePartners
import ru.tpu.project.core.domain.user.roles.UserCapability.CanManageRoles

case class Admin(
  userId: UserId
) extends Role:
  override val typeMeta = Admin

object Admin extends RoleObject:
  override val capabilities = Set(
    CanManageRoles,
    CanManagePartners,
    CanCreateProjects,
    CanEditSkills
  )
  override val managedAutomatically = false
  override val name = "Admin"

  given Encoder[Admin] = deriveEncoder
  given Decoder[Admin] = deriveDecoder
