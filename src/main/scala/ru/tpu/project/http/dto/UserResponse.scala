package ru.tpu.project.http.dto

import io.circe.Encoder
import io.circe.generic.semiauto.*
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.user.roles.{RoleName, UserCapability}
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.{UserId, UserMeta}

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
