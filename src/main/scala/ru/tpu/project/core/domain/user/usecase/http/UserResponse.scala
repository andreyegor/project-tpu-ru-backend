package ru.tpu.project.core.domain.user.usecase.http

import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserMeta
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.UserCapability
// DTO для ответа клиенту, содержит основную информацию о пользователе.
case class UserResponse(
  userId: UserId,
  profilePicture: Option[LimitedString[0, 2047]],
  capabilities: Set[UserCapability],
  roles: Map[String, Role],
  meta: UserMeta
)
object UserResponse:
  given Encoder[UserResponse] = deriveEncoder

  def fromUser(user: User): UserResponse =
    UserResponse(
      userId = user.userId,
      profilePicture = user.profilePicture,
      capabilities = user.capabilities,
      roles = user.roles.map(r => (r.getClass.getSimpleName -> r)).toMap,
      meta = user.meta
    )
