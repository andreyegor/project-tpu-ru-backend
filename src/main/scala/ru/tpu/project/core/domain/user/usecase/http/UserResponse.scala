package ru.tpu.project.core.domain.user.usecase.http

import io.circe.Encoder
import io.circe.generic.semiauto._
import io.scalaland.chimney.dsl._

import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserMeta
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.usecase.http.RoleResponceUpdate
// DTO для ответа клиенту, содержит основную информацию о пользователе.
case class UserResponse(
  userId: UserId,
  profilePicture: Option[LimitedString[0, 2047]],
  capabilities: Set[UserCapability],
  roles: Map[String, RoleResponceUpdate],
  meta: UserMeta
)
object UserResponse:
  given Encoder[UserResponse] = deriveEncoder

  def fromUser(user: User): UserResponse =
    user
      .into[UserResponse]
      .withFieldComputed(_.roles, u => u.roles.map(r => r.getClass.getSimpleName -> RoleResponceUpdate.fromRole(r)).toMap)
      .transform
