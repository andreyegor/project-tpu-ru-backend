package ru.tpu.project.core.service.auth

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite

import java.time.Instant

import ru.tpu.project.core.algebra.client.university.UniversityApi
import ru.tpu.project.core.algebra.crypto.Hasher
import ru.tpu.project.core.algebra.crypto.TokenEncryptor
import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.algebra.repository.OauthSessionRepository
import ru.tpu.project.core.algebra.repository.SessionRepository
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.session.Session
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.session.SessionRefreshToken
import ru.tpu.project.core.domain.session.SessionRefreshTokenHash
import ru.tpu.project.core.domain.uniapi.ApiStudentData
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.uniapi.oauth.EncryptedOAuthRefreshToken
import ru.tpu.project.core.domain.uniapi.oauth.OAuthAccessToken
import ru.tpu.project.core.domain.uniapi.oauth.OAuthRefreshToken
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.uniapi.oauth.OauthShortTermSession
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class AuthServiceSpec extends CatsEffectSuite:
  given Hasher = new Hasher {
    override def hash(value: String): String = s"hashed-$value"
    override def verify(hash: String, token: String): Boolean =
      hash == s"hashed-$token"
  }

  def mockTokensBuilder: TokensBuilder[IO] = new TokensBuilder[IO]:
    override def buildAccessToken(userId: UserId): IO[SessionAccessToken] =
      IO.pure(SessionAccessToken("mock-access-token"))
    override def decodeAccessToken(accessToken: SessionAccessToken): cats.data.OptionT[IO, UserId] =
      cats.data.OptionT.pure(UserId(1))
    override def buildRefreshToken: SessionRefreshToken =
      SessionRefreshToken("mock-refresh-token")

  def mockTokenEncryptor: TokenEncryptor = new TokenEncryptor:
    override def encrypt(token: OAuthRefreshToken): EncryptedOAuthRefreshToken =
      EncryptedOAuthRefreshToken("encrypted-mock-" + token.value)
    override def decrypt(encrypted: EncryptedOAuthRefreshToken): OAuthRefreshToken =
      OAuthRefreshToken(encrypted.value.replaceFirst("encrypted-mock-", ""))

  def mockOAuthSuccess: UniversityApi[IO] = new UniversityApi[IO]:
    override def login(code: String, codeVerifier: String): EitherT[IO, ClientError, OauthShortTermSession] =
      val now = Instant.now()
      EitherT.pure(OauthShortTermSession(
        OAuthAccessToken("access-token-123"),
        OAuthRefreshToken("refresh-token-456"),
        now,
        now.plusSeconds(3600)
      ))

    override def refresh(session: OauthLongTermSession): EitherT[IO, ClientError, OauthShortTermSession] =
      val now = Instant.now()
      EitherT.pure(OauthShortTermSession(
        OAuthAccessToken("new-access-token"),
        OAuthRefreshToken("new-refresh-token"),
        now,
        now.plusSeconds(3600)
      ))

    override def logout(session: OauthShortTermSession): EitherT[IO, ClientError, Unit] =
      EitherT.pure(())

    override def getUserData(session: OauthShortTermSession): EitherT[IO, ClientError, ApiUserData] =
      EitherT.pure(ApiUserData(
        userId = UserId(1),
        email = Email.unsafe("user@tpu.ru"),
        profilePicture = Some(LimitedString.trust[0, 2047]("https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQS9h4zxHYUJbMaRIyU_mZrwfEeBaGHuV-Cyw&s")),
        firstName = LimitedString.unsafe[1, 128]("Иван"),
        lastName = LimitedString.unsafe[1, 128]("Иванов")
      ))

    override def getStudentData(session: OauthShortTermSession): EitherT[IO, ClientError, Option[ApiStudentData]] =
      EitherT.pure(Some(ApiStudentData(
        course = Course.First,
        school = School.ISHE,
        group = LimitedString.unsafe[0, 63]("IT-21")
      )))

  def mockOAuthFailure: UniversityApi[IO] = new UniversityApi[IO]:
    override def login(code: String, codeVerifier: String): EitherT[IO, ClientError, OauthShortTermSession] =
      EitherT.leftT(ClientError.AuthFailed())
    override def refresh(session: OauthLongTermSession): EitherT[IO, ClientError, OauthShortTermSession] =
      EitherT.leftT(ClientError.AuthFailed())
    override def logout(session: OauthShortTermSession): EitherT[IO, ClientError, Unit] =
      EitherT.pure(())
    override def getUserData(session: OauthShortTermSession): EitherT[IO, ClientError, ApiUserData] =
      EitherT.leftT(ClientError.AuthFailed())
    override def getStudentData(session: OauthShortTermSession): EitherT[IO, ClientError, Option[ApiStudentData]] =
      EitherT.leftT(ClientError.AuthFailed())

  def mockUserRepositorySuccess: UserRepository[IO] = new UserRepository[IO]:
    override def find(userId: UserId): EitherT[IO, RepositoryError, Option[User]] =
      EitherT.pure(None) // Новый пользователь

    override def find(userIds: Set[UserId]): EitherT[IO, RepositoryError, Set[User]] =
      EitherT.pure(Set())

    override def createOrUpdate(dto: DtoUserUpdate): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(1)

    override def createOrUpdateRole[R <: ru.tpu.project.core.domain.user.roles.Role](role: ru.tpu.project.core.domain.user.roles.Role): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(1)

    override def deleteRole[R <: ru.tpu.project.core.domain.user.roles.Role](userId: UserId): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(0)

    override def getRole[R <: ru.tpu.project.core.domain.user.roles.Role](u: UserId): EitherT[IO, RepositoryError, R] =
      EitherT.leftT(RepositoryError.NotFound())

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(1)

    override def findAllUserIds: EitherT[IO, RepositoryError, List[UserId]] =
      EitherT.pure(List())

    override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.pure(None)

    override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)

  def mockSessionRepositorySuccess: SessionRepository[IO] = new SessionRepository[IO]:
    override def create(session: Session): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(1)

    override def findAndRevoke(hash: SessionRefreshTokenHash): EitherT[IO, RepositoryError, Option[Session]] =
      val now = Instant.now()
      val session = Session(
        sessionId = ru.tpu.project.core.domain.session.SessionId.random,
        userId = UserId(1),
        tokenHash = hash,
        issuedAt = now.minusSeconds(100),
        expiresAt = now.plusSeconds(86400),
        isRevoked = false
      )
      EitherT.pure(Some(session))

    override def revokeAll(userId: UserId): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(0)

  def mockOauthSessionRepositorySuccess: OauthSessionRepository[IO] = new OauthSessionRepository[IO]:
    override def create(session: OauthLongTermSession): EitherT[IO, RepositoryError, Int] =
      EitherT.pure(1)

    override def findLastActiveAndRevoke(hash: SessionRefreshTokenHash): EitherT[IO, RepositoryError, Option[OauthLongTermSession]] =
      EitherT.pure(None)

    override def findNewestOlderThanAndRevoke(days: Long, now: java.time.Instant): EitherT[IO, RepositoryError, List[(UserId, OauthLongTermSession)]] =
      EitherT.pure(List())

    override def findLastByUserId(userId: UserId): EitherT[IO, RepositoryError, Option[OauthLongTermSession]] =
      EitherT.pure(None)

  test("login should succeed with valid credentials") {
    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthSuccess,
      mockUserRepositorySuccess,
      mockSessionRepositorySuccess,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val result = authService.login("auth-code-123", "code-verifier-456").value.unsafeRunSync()

    result match
      case Right((accessToken, refreshToken)) =>
        assertEquals(accessToken.value, "mock-access-token")
        assertEquals(refreshToken.value, "mock-refresh-token")
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("login should fail when OAuth returns error") {
    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthFailure,
      mockUserRepositorySuccess,
      mockSessionRepositorySuccess,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val result = authService.login("invalid-code", "invalid-verifier").value.unsafeRunSync()

    assert(result.isLeft)
  }

  test("logout should succeed with valid session") {
    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthSuccess,
      mockUserRepositorySuccess,
      mockSessionRepositorySuccess,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val refreshToken = SessionRefreshToken("mock-refresh-token")
    val result = authService.logout(refreshToken).value.unsafeRunSync()

    assertEquals(result, Right(()))
  }

  test("logout should fail when session not found") {
    val mockSessionRepo = new SessionRepository[IO]:
      override def create(session: Session): EitherT[IO, RepositoryError, Int] =
        EitherT.pure(1)
      override def findAndRevoke(hash: SessionRefreshTokenHash): EitherT[IO, RepositoryError, Option[Session]] =
        EitherT.pure(None) // Сессия не найдена
      override def revokeAll(userId: UserId): EitherT[IO, RepositoryError, Int] =
        EitherT.pure(0)

    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthSuccess,
      mockUserRepositorySuccess,
      mockSessionRepo,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val refreshToken = SessionRefreshToken("invalid-token")
    val result = authService.logout(refreshToken).value.unsafeRunSync()

    assert(result.isLeft)
  }

  test("refresh should succeed with valid session") {
    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthSuccess,
      mockUserRepositorySuccess,
      mockSessionRepositorySuccess,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val refreshToken = SessionRefreshToken("mock-refresh-token")
    val result = authService.refresh(refreshToken).value.unsafeRunSync()

    result match
      case Right((accessToken, newRefreshToken)) =>
        assertEquals(accessToken.value, "mock-access-token")
        assertEquals(newRefreshToken.value, "mock-refresh-token")
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("refresh should fail with expired session") {
    val mockSessionRepo = new SessionRepository[IO]:
      override def create(session: Session): EitherT[IO, RepositoryError, Int] =
        EitherT.pure(1)
      override def findAndRevoke(hash: SessionRefreshTokenHash): EitherT[IO, RepositoryError, Option[Session]] =
        val now = Instant.now()
        val expiredSession = Session(
          sessionId = ru.tpu.project.core.domain.session.SessionId.random,
          userId = UserId(1),
          tokenHash = hash,
          issuedAt = now.minusSeconds(100000),
          expiresAt = now.minusSeconds(1000), // истекла
          isRevoked = false
        )
        EitherT.pure(Some(expiredSession))
      override def revokeAll(userId: UserId): EitherT[IO, RepositoryError, Int] =
        EitherT.pure(0)

    val authService = AuthService.impl(
      mockTokensBuilder,
      mockOAuthSuccess,
      mockUserRepositorySuccess,
      mockSessionRepo,
      mockOauthSessionRepositorySuccess,
      mockTokenEncryptor
    )

    val refreshToken = SessionRefreshToken("expired-token")
    val result = authService.refresh(refreshToken).value.unsafeRunSync()

    assert(result.isLeft)
  }
