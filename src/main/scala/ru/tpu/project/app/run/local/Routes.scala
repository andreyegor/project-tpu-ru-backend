package ru.tpu.project.app.run.local

import cats.effect.Async
import cats.syntax.all.toSemigroupKOps
import org.http4s.HttpRoutes

import ru.tpu.project.app.domain.Modules
import ru.tpu.project.http.routes.auth.AuthRoutes
import ru.tpu.project.http.routes.user.UserRoutes

object Routes:
  def make[F[_]: Async](modules: Modules[F]): HttpRoutes[F] =
    val authed = UserRoutes.authed(modules.userService, modules.tokensBuilder) <+>
      AuthRoutes.authed(modules.tokensBuilder)

    val public = AuthRoutes.public(
      modules.authServise,
      modules.securityCookiesProvider
    ) <+> UserRoutes.public(modules.userService)

    authed <+> public

