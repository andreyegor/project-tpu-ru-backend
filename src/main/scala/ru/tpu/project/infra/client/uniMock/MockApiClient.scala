package ru.tpu.project.infra.client.uniMock

import cats.Monad
import cats.data.EitherT
import cats.effect.Clock

import ru.tpu.project.core.algebra.client.university.UniversityApi
import ru.tpu.project.core.domain.common.strings.*
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.uniapi.*
import ru.tpu.project.core.domain.uniapi.oauth.OAuthAccessToken
import ru.tpu.project.core.domain.uniapi.oauth.OAuthRefreshToken
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.uniapi.oauth.OauthShortTermSession
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.student.*

object MockAPIClient:
  def impl[F[_]: Clock: Monad](): UniversityApi[F] = new UniversityApi[F]:
    override def login(
      code: String,
      codeVerifier: String,
      redirectUri: Option[String]
    ): EitherT[F, ClientError, OauthShortTermSession] =
      for {
        now <- EitherT.liftF(Clock[F].realTimeInstant)
      } yield
        OauthShortTermSession.create(
          OAuthAccessToken("мяу"),
          OAuthRefreshToken("гав"),
          now
        )

    override def refresh(
      session: OauthLongTermSession
    ): EitherT[F, ClientError, OauthShortTermSession] =
      for {
        now <- EitherT.liftF(Clock[F].realTimeInstant)
      } yield
        OauthShortTermSession.create(
          OAuthAccessToken("мяу"),
          OAuthRefreshToken("гав"),
          now
        )

    override def logout(session: OauthShortTermSession): EitherT[F, ClientError, Unit] = EitherT.rightT[F, ClientError](())

    override def getUserData(
      session: OauthShortTermSession
    ): EitherT[F, ClientError, ApiUserData] =
      EitherT.rightT[F, ClientError](
        ApiUserData(
          UserId(1),
          Email.unsafe("a@b.ru"),
          None,
          LimitedString.unsafe[1, 128]("Иван"),
          LimitedString.unsafe[1, 128]("Иванов"),
          None
        )
      )

    override def getStudentData(
      session: OauthShortTermSession
    ): EitherT[F, ClientError, Option[ApiStudentData]] =
      EitherT.rightT[F, ClientError](
        Some(ApiStudentData(
          Course.First,
          School.ISHITR,
          LimitedString.unsafe[0, 63]("1a11")
        ))
      )
