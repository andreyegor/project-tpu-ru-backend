package ru.tpu.project.http.dto

import io.circe.Encoder
import io.circe.generic.semiauto._

import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserMeta
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.student.Student

// DTO для ответа клиенту, содержит основную информацию о пользователе.
case class UserResponse(
  userId: UserId,
  profilePicture: Option[LimitedString[0, 2047]],
  capabilities: Set[UserCapability],
  meta: UserMeta,
  student: Option[Student],
  roles: Set[RoleName]
)
object UserResponse:
  given Encoder[UserResponse] = deriveEncoder
