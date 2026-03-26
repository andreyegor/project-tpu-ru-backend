package ru.tpu.project.infra.client.tpu.implementation

import ru.tpu.project.core.domain.common.strings._
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.user.UserId

private[tpu] case class ApiUserResp(
  user_id: UserId,
  email: Email,
  lichnost: Lichnost
):
  def toApiUserData(profilePic: Option[LimitedString[0, 2047]]): ApiUserData =
    ApiUserData(user_id, email, profilePic, lichnost.imya, lichnost.familiya)

private[tpu] case class Lichnost(
  familiya: LimitedString[1, 128],
  imya: LimitedString[1, 128]
)
