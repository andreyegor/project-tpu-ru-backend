package ru.tpu.project.http.middleware

import cats.Functor
import cats.data.Kleisli
import cats.data.OptionT
import cats.syntax.all._
import org.http4s.Header
import org.http4s.HttpRoutes
import org.http4s.Response
import org.typelevel.ci._

object SecurityHeadersMiddleware:
  def middleware[F[_]: Functor](routes: HttpRoutes[F]): HttpRoutes[F] =
    Kleisli { req =>
      OptionT {
        routes(req).value.map(_.map(addSecurityHeaders))
      }
    }

  private def addSecurityHeaders[F[_]](resp: Response[F]): Response[F] =
    resp.putHeaders(
      Header.Raw(ci"X-Content-Type-Options", "nosniff"),
      Header.Raw(ci"X-Frame-Options", "DENY"),
      Header.Raw(ci"Referrer-Policy", "strict-origin-when-cross-origin"),
      Header.Raw(ci"Permissions-Policy", "geolocation=(), microphone=()"),
      Header.Raw(
        ci"Strict-Transport-Security",
        "max-age=63072000; includeSubDomains; preload"
      )
    )
