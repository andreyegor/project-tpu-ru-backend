package ru.tpu.project.core.service.user

import io.circe.Encoder
import io.circe.generic.semiauto.*
import io.scalaland.chimney.dsl.*

import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId

case class UserCard(
  userId: UserId,
  email: Email,
  profilePicture: Option[LimitedString[0, 2047]],
  roles: Set[String],
  meta: UserCardResponseMeta
)
case class UserCardResponseMeta(
  firstName: LimitedString[1, 255],
  lastName: LimitedString[1, 255],
)
object UserCard:
  given Encoder[UserCardResponseMeta] = deriveEncoder

  def fromUser(user: User): UserCard =
    user
      .into[UserCard]
      .withFieldUnused(_.capabilities)
      .withFieldComputed(_.roles, u => u.roles.map(r => r.getClass.getSimpleName))
      .withFieldComputed(_.meta, u => UserCardResponseMeta(u.meta.firstName, u.meta.lastName))
      .transform
