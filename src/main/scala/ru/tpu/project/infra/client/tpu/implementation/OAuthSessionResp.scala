package ru.tpu.project.infra.client.tpu.implementation

import ru.tpu.project.core.domain.uniapi.OAuthSession

private[tpu] case class OAuthSessionResp(
  access_token: String,
  refresh_token: String
):
  def toOAuthSession: OAuthSession =
    OAuthSession(access_token, refresh_token)
