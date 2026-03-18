package ru.tpu.project.core.algebra.client.university

import cats.data.EitherT
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.uniapi._

trait UniversityApi[F[_]]:
  def oAuthLogin(
    code: String,
    codeVerifier: String
  ): EitherT[F, ClientError, OAuthSession]
  def logout(session: OAuthSession): EitherT[F, ClientError, Unit]
  def getUserData(
    session: OAuthSession
  ): EitherT[F, ClientError, ApiUserData]
  def getStudentData(
    session: OAuthSession
  ): EitherT[F, ClientError, Option[ApiStudentData]]
