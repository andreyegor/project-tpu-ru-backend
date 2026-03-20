package ru.tpu.project.core.algebra.client.university

import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.uniapi._
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.uniapi.oauth.OauthShortTermSession

import cats.data.EitherT

trait UniversityApi[F[_]]:
  def login(
    code: String,
    codeVerifier: String
  ): EitherT[F, ClientError, OauthShortTermSession]
  def refresh(
    session: OauthLongTermSession
  ): EitherT[F, ClientError, OauthShortTermSession]
  def logout(session: OauthShortTermSession): EitherT[F, ClientError, Unit]
  def getUserData(
    session: OauthShortTermSession
  ): EitherT[F, ClientError, ApiUserData]
  def getStudentData(
    session: OauthShortTermSession
  ): EitherT[F, ClientError, Option[ApiStudentData]]
