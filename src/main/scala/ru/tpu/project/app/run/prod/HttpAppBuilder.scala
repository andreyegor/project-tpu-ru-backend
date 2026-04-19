package ru.tpu.project.app.run.prod

import cats.effect.Async
import cats.syntax.all._
import org.http4s.HttpApp
import org.http4s._
import org.http4s.headers.Origin
import org.http4s.implicits._
import org.http4s.server.Router
import org.http4s.server.middleware.CORS
import org.http4s.server.middleware.ErrorAction
import org.http4s.server.middleware.RequestId
import org.http4s.server.middleware.ResponseTiming
import org.http4s.server.middleware.{Logger => Http4sLogger}
import org.typelevel.log4cats.Logger
import scala.concurrent.duration._

import ru.tpu.project.app.domain.Modules

object HttpAppBuilder:
  def build[F[_]: Async](
    modules: Modules[F]
  )(using
    L: Logger[F]
  ): F[HttpApp[F]] =

    val allowedOrigins = Set(
      Origin.Host(Uri.Scheme.https, Uri.RegName("project.tpuadmin.ru")),
      Origin.Host(Uri.Scheme.https, Uri.RegName("project.tpu.ru"))
    )

    val corsMiddleware = CORS.policy
      .withAllowOriginHost(allowedOrigins)
      .withAllowCredentials(true)
      .withMaxAge(1.day)

    val routes = Routes.make(modules)
    val baseApp =
      corsMiddleware(Router("/api" -> routes)).orNotFound
    val withLogger: HttpApp[F] = makeLoggedApp(baseApp)

    withLogger.pure[F]

  private def makeLoggedApp[F[_]: Async](
    baseApp: HttpApp[F]
  )(using
    L: Logger[F]
  ): HttpApp[F] =
    // Переписать на что-то более понятное и подробное
    // val withReqId: HttpApp[F] = RequestId.httpApp(baseApp)

    val withLogger = Http4sLogger.httpApp(
      logHeaders = false,
      logBody = true,
      logAction = Some((msg: String) => L.info(msg))
    )(baseApp)

    val withTiming = ResponseTiming.apply(withLogger)

    ErrorAction(
      withTiming,
      (req: Request[F], err: Throwable) =>
        L.error(err)(
          s"Unhandled error for request ${req.method} ${req.uri}, reqId=${req.attributes.lookup(RequestId.requestIdAttrKey).getOrElse("none")}"
        )
    )
