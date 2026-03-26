package ru.tpu.project.app.prod

import cats.effect.Async
import cats.syntax.all.toSemigroupKOps
import org.http4s.HttpRoutes

import ru.tpu.project.app.domain.Modules
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes._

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
