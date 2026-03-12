package ru.tpu.project.infra.client.tpu.implementation

import ru.tpu.project.core.domain.common.strings._
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.user.UserId

private[tpu] case class ApiUserResp(
    user_id: UserId,
    email: Email,
    lichnost: Lichnost
):
  def toApiUserData: ApiUserData =
    ApiUserData(user_id, email, lichnost.imya, lichnost.familiya)

private[tpu] case class Lichnost(
    familiya: LimitedString[1, 128],
    imya: LimitedString[1, 128]
)
