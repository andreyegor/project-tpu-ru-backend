package ru.tpu.project.app.prod

import cats.effect.Async
import cats.syntax.all.toSemigroupKOps
import org.http4s.HttpRoutes
import ru.tpu.project.app.domain.Modules
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.*

object Routes:
  def make[F[_]: Async](modules: Modules[F]): HttpRoutes[F] =
    val public = AuthRoutes.public(
      modules.authServise,
      modules.securityCookiesProvider
    )
    
      // TODO: удалить лишние закомменченные строки, если они больше не нужны
      // Я не до конца понимаю что тут происходит, поэтому не буду удалять пока что
      // Просто оставляю то, что работает
    
    
    //   <+> UserRoutes.public(modules.userServise) <+>
    //   ProjectRoutes.public(modules.projectServise)

     val authed = UserRoutes.authed(modules.userService) <+>
       AuthRoutes.authed
//    <+>
//       ProjectRoutes.authed(modules.projectServise) <+>
//       ApplicationRoutes.authed(modules.applicationServise) <+>
//       CatRoutes.authed(modules.catService)

     val AuthMidImpl = AuthenticationMiddleware
       .impl[F](modules.tokensBuilder, modules.securityCookiesProvider)

     public <+> AuthMidImpl(authed)
//    public
