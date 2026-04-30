package ru.tpu.project.core.domain.user.roles.curator

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.*
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.{Role, RoleObject, UserCapability}

case class Curator(
  userId: UserId
) extends Role:
  override val typeMeta = Curator

object Curator extends RoleObject:
  override val capabilities = Set(
    UserCapability.CanCreateProjects
  )
  override val managedAutomatically = false
  override val name = "Curator"
  given Encoder[Curator] = deriveEncoder
  given Decoder[Curator] = deriveDecoder
