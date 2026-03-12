package ru.tpu.project.app.prod

import cats.effect.Async
import cats.effect.Resource
import cats.syntax.all._
import com.comcast.ip4s._
import fs2.io.net.Network
import org.http4s.Uri
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.ember.server.EmberServerBuilder
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import ru.tpu.project._
import ru.tpu.project.infra.client.tpu.TPUAPIConfig

object ShowcasebackendServer:
  def run[F[_]: Async: Network]: F[Nothing] = {
    given Logger[F] = Slf4jLogger.getLogger[F]

    for {
      secrets <- Resource.eval(loadSecrets)
      (repoSecrets, modulesSecrets) = secrets
      httpClient <- EmberClientBuilder.default[F].build
      _ <- Resource.eval(Repository.migrate[F](repoSecrets))
      repo <- Repository.postgresTransactor[F](repoSecrets)
      modules <- ModulesBuilder.make[F](modulesSecrets, httpClient, repo)
      httpApp <- Resource.eval(HttpAppBuilder.build[F](modules))
      _ <- EmberServerBuilder
        .default[F]
        .withHost(ipv4"0.0.0.0")
        .withPort(port"8080")
        .withHttpApp(httpApp)
        .build
    } yield ()
  }.useForever

  private def envOrWarn[F[_]: Async](name: String, default: String)(using
      logger: Logger[F]
  ): F[String] =
    sys.env.get(name) match {
      case Some(value) => Async[F].pure(value)
      case None        =>
        logger
          .warn(s"ATTENTION you are using DEFAULT value for $name: $default")
          .as(default)
    }

  private def envOrFail[F[_]: Async](name: String): F[String] =
    sys.env.get(name) match
      case Some(value) => Async[F].pure(value)
      case None        =>
        Async[F].raiseError(
          new IllegalStateException(
            s"Environment variable '$name' must be defined"
          )
        )

  def loadSecrets[F[_]: Async](using
      Logger[F]
  ): F[(Repository.Secrets, ModulesBuilder.Secrets)] =
    for {
      jdbc <- envOrFail("JDBC_DATABASE_URL")
      tokensKey <- envOrFail("TOKENS_SECRET_KEY")
      apiDomain <- envOrWarn("TPU_API_DOMAIN", "https://api.tpu.ru").map(
        Uri.unsafeFromString(_)
      )
      oauthDomain <- envOrWarn("TPU_OAUTH_DOMAIN", "https://oauth.tpu.ru").map(
        Uri.unsafeFromString(_)
      )
      oauthRedirectUri <- envOrWarn(
        "TPU_OAUTH_REDIRECT_URI",
        "https://showcase.example/callback"
      ).map(Uri.unsafeFromString(_))
      apiKey <- envOrFail("TPU_API_KEY")
      oAuthClientID <- envOrWarn("TPU_OAUTH_CLIENT_ID", "my-app-214-52013392")
      oAuthClientSecret <- envOrFail("TPU_OAUTH_CLIENT_SECRET")
      apiConfig = TPUAPIConfig(
        apiDomain,
        oauthDomain,
        oauthRedirectUri,
        apiKey,
        oAuthClientID,
        oAuthClientSecret
      )
    } yield (
      Repository.Secrets(jdbc),
      ModulesBuilder.Secrets(tokensKey, apiConfig)
    )
