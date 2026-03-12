package ru.tpu.project.app.prod

// import cats.syntax.all.*
import cats.effect.Async
import org.http4s.HttpRoutes
import ru.tpu.project.app.domain.Modules
import ru.tpu.project.http.routes._

object Routes:
  def make[F[_]: Async](modules: Modules[F]): HttpRoutes[F] =
    val public = AuthRoutes.public(
      modules.authServise,
      modules.securityCookiesProvider
    )
    //   <+> UserRoutes.public(modules.userServise) <+>
    //   ProjectRoutes.public(modules.projectServise)

    // val authed = UserRoutes.authed(modules.userServise) <+>
    //   AuthRoutes.authed <+>
    //   ProjectRoutes.authed(modules.projectServise) <+>
    //   ApplicationRoutes.authed(modules.applicationServise) <+>
    //   CatRoutes.authed(modules.catService)

    // val AuthMidImpl = AuthenticationMiddleware
    //   .impl[F](modules.tokensBuilder, modules.securityCookiesProvider)

    // public <+> AuthMidImpl(authed)
    public
