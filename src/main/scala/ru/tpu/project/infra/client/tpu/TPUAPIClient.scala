package ru.tpu.project.infra.client.tpu

import cats.data.EitherT
import cats.effect.Async
import cats.effect.Clock
import cats.effect.kernel.Sync
import cats.syntax.all._
import io.circe.Decoder
import io.circe.generic.auto._
import org.http4s._
import org.http4s.circe.CirceEntityDecoder.circeEntityDecoder
import org.http4s.circe._
import org.http4s.client.Client
import org.http4s.headers._
import org.typelevel.ci.CIStringSyntax
import ru.tpu.project.algebra.client.UniversityApi
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.uniapi._
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.infra.client.tpu.implementation._

import java.net.SocketTimeoutException
import java.util.concurrent.TimeoutException
import scala.concurrent.duration._

object TPUAPIClient:
  def impl[F[_]: Async: Clock](
      config: TPUAPIConfig,
      httpClient: Client[F]
  ): UniversityApi[F] = new UniversityApi[F] {
    override def oAuthLogin(
        code: String,
        codeVerifier: String
    ): EitherT[F, ClientError, OAuthSession] =
      val uri = config.oauthDomain
        .withPath(Uri.Path.unsafeFromString("/access_token"))
        .withQueryParams(
          Map(
            "client_id" -> config.oAuthClientID,
            "client_secret" -> config.oAuthClientSecret,
            "code" -> code,
            "grant_type" -> "authorization_code",
            "code_verifier" -> codeVerifier,
            "redirect_uri" -> config.oAuthRedirectUri.renderString
          )
        )
      val req = Request[F](Method.GET, uri)

      autoRun[OAuthSessionResp](req).map(_.toOAuthSession)

    @deprecated("Я не опнял как логаутиться, потом разберусь")
    override def logout(session: OAuthSession): EitherT[F, ClientError, Unit] =
      val uri =
        config.oauthDomain.withPath(Uri.Path.unsafeFromString("/logout"))
      val req = Request[F](Method.GET, uri).withHeaders(
        Authorization(
          Credentials.Token(AuthScheme.Bearer, session.refreshToken)
        )
      )
      autoRun[Unit](req)

    override def getUserData(
        session: OAuthSession
    ): EitherT[F, ClientError, ApiUserData] =
      val uri =
        config.apiDomain.withPath(Uri.Path.unsafeFromString("/v2/auth/user"))
      val req = Request[F](Method.GET, uri).withHeaders(
        Header.Raw(ci"apiKey", config.apiKey),
        Authorization(Credentials.Token(AuthScheme.Bearer, session.accessToken))
      )
      autoRun[ApiUserResp](req).map(_.toApiUserData)

    override def getStudentData(
        session: OAuthSession
    ): EitherT[F, ClientError, Option[ApiStudentData]] =
      val infoStudyUri = config.apiDomain
        .withPath(Uri.Path.unsafeFromString("v2/student/info-study"))
      val infoStudyReq = Request[F](Method.GET, infoStudyUri).withHeaders(
        Header.Raw(ci"apiKey", config.apiKey),
        Authorization(
          Credentials.Token(AuthScheme.Bearer, session.accessToken)
        )
      )
      val infoShortUri = config.apiDomain
        .withPath(Uri.Path.unsafeFromString("v2/student/info-short"))
      val infoShortReq = Request[F](Method.GET, infoShortUri).withHeaders(
        Header.Raw(ci"apiKey", config.apiKey),
        Authorization(
          Credentials.Token(AuthScheme.Bearer, session.accessToken)
        )
      )

      // TODO сделано по доступной информации
      // Неясно как будет выглядеть информация если человек не был студентом
      // Или студент бывший
      for {
        studyOpt <- EitherT(autoRun[ApiInfoStudyResp](infoStudyReq).value.map {
          case Right(some)                      => Right(Some(some))
          case Left(_: ClientError.InvalidJson) => Right(None)
          case Left(other)                      => Left(other)
        })
        shortOpt <- EitherT(autoRun[ApiInfoShortResp](infoShortReq).value.map {
          case Right(some)                      => Right(Some(some))
          case Left(_: ClientError.InvalidJson) => Right(None)
          case Left(other)                      => Left(other)
        })
        now <- EitherT.liftF(Clock[F].realTimeInstant)
      } yield {
        for {
          study <- studyOpt.map(_.data.studies)
          short <- shortOpt.map(_.data.studies)
          studyMap = study.map(st => (st.id, st)).toMap
          zipped = short.flatMap(sh => studyMap.get(sh.id).map(st => (st, sh)))
          filtered = zipped.filter { case (st, sh) =>
            st.course.isDefined && sh.school.isDefined && !st.isGraduated(now)
          }
          actual <- filtered.maxByOption(_(0).id)
          group = actual(0).group
          course <- actual(0).course
          school <- actual(1).school
        } yield ApiStudentData(
          course,
          school,
          LimitedString.unsafe[0, 63](group)
        )
      }

    private def autoRun[D: Decoder](
        req: Request[F]
    ): EitherT[F, ClientError, D] =
      EitherT(retryWithBackoff(executeRequest[D](req)))

    private def executeRequest[D: Decoder](
        req: Request[F]
    ): F[Either[ClientError, D]] =
      httpClient
        .run(req)
        .use { resp =>
          resp.status match {
            case Status.Ok =>
              resp.as[D].map(Right(_))

            case Status.Unauthorized | Status.Forbidden =>
              Sync[F].pure(Left(ClientError.AuthFailed()))

            case Status.BadRequest =>
              Sync[F].pure(Left(ClientError.BadRequest()))

            case other =>
              Sync[F].pure(Left(ClientError.UnexpectedStatus()))
          }
        }
        .handleErrorWith {
          case _: TimeoutException | _: SocketTimeoutException =>
            Sync[F].pure(Left(ClientError.Timeout()))
          case _: org.http4s.MalformedMessageBodyFailure =>
            Sync[F].pure(Left(ClientError.InvalidJson()))
          case e =>
            Sync[F].raiseError(e)
        }

    private def retryWithBackoff[A](
        fa: F[Either[ClientError, A]],
        delay: FiniteDuration = 100.millis,
        maxRetries: Int = 3
    ): F[Either[ClientError, A]] =
      def go(retriesLeft: Int): F[Either[ClientError, A]] =
        if retriesLeft <= 0 then fa
        else
          fa.flatMap {
            case result @ Right(_) => Sync[F].pure(result)
            case error @ Left(
                  _: ClientError.Timeout | _: ClientError.UnexpectedStatus
                ) =>
              if retriesLeft > 1 then
                cats.effect.Temporal[F].sleep(delay) >> go(retriesLeft - 1)
              else Sync[F].pure(error)
            case error => Sync[F].pure(error)
          }

      go(maxRetries)
  }
