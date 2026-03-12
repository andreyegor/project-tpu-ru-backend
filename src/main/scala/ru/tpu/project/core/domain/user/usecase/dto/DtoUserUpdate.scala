package ru.tpu.project.core.domain.user.usecase.dto
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.user._

case class DtoUserUpdate(
    userID: UserId,
    email: Option[Email] = None,
    meta: Option[DtoUserUpdateMeta] = None
)

object DtoUserUpdate:
  def fromApiUserData(apiUserData: ApiUserData): DtoUserUpdate =
    DtoUserUpdate(
      apiUserData.userId,
      Some(apiUserData.email),
      Some(
        DtoUserUpdateMeta(
          Some(apiUserData.firstName),
          Some(apiUserData.lastName)
        )
      )
    )
