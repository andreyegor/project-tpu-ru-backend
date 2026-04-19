package ru.tpu.project.app.run.local

import cats.effect.Async
import cats.syntax.all.toSemigroupKOps
import org.http4s.HttpRoutes

import ru.tpu.project.app.domain.Modules
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.auth.AuthRoutes
import ru.tpu.project.http.routes.user.UserRoutes

object Routes:
  def make[F[_]: Async](modules: Modules[F]): HttpRoutes[F] =
    val public = AuthRoutes.public(
      modules.authServise,
      modules.securityCookiesProvider
    ) <+> UserRoutes.public(modules.userService)

    val authed = UserRoutes.authed(modules.userService) <+>
      AuthRoutes.authed

    val AuthMidImpl = AuthenticationMiddleware
      .impl[F](modules.tokensBuilder, modules.securityCookiesProvider)

    public <+> AuthMidImpl(authed)
