package ru.tpu.project.app.domain

import ru.tpu.project._
import ru.tpu.project.core._

final case class Modules[F[_]](
  tokensBuilder: algebra.crypto.TokensBuilder[F],
  authServise: service.auth.AuthService[F],
  userService: service.user.UserService[F],
  securityCookiesProvider: algebra.http.SecurityCookiesProvider,
  oauthSessionRepo: algebra.repository.OauthSessionRepository[F],
  userRepo: algebra.repository.UserRepository[F],
  sessionRepo: algebra.repository.SessionRepository[F],
  uniApiClient: algebra.client.university.UniversityApi[F],
  tokenEncryptor: algebra.crypto.TokenEncryptor
)
