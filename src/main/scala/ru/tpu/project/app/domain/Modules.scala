package ru.tpu.project.app.domain

import ru.tpu.project._
import ru.tpu.project.core._

final case class Modules[F[_]](
    tokensBuilder: algebra.crypto.TokensBuilder[F],
    authServise: service.auth.AuthService[F],
    securityCookiesProvider: algebra.http.SecurityCookiesProvider
)
