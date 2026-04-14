package ru.tpu.project.core.job

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

import java.time.Instant

import ru.tpu.project.core.algebra.client.university.UniversityApi
import ru.tpu.project.core.algebra.crypto.TokenEncryptor
import ru.tpu.project.core.algebra.repository.OauthSessionRepository
import ru.tpu.project.core.algebra.repository.SessionRepository
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings._
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.uniapi.ApiStudentData
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.uniapi.oauth.EncryptedOAuthRefreshToken
import ru.tpu.project.core.domain.uniapi.oauth.OAuthAccessToken
import ru.tpu.project.core.domain.uniapi.oauth.OAuthRefreshToken
import ru.tpu.project.core.domain.uniapi.oauth.OauthLongTermSession
import ru.tpu.project.core.domain.uniapi.oauth.OauthShortTermSession
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles._
import ru.tpu.project.core.domain.user.roles.student._
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

class UpdateUserDataJobSpec extends CatsEffectSuite:

  test("run should update user and create new long term session") {
    val now = Instant.now()
    val userId = UserId(123)

    var updated = false
    var roleCreated = false
    var oauthCreated: Option[OauthLongTermSession] = None

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) =
        EitherT.fromEither[IO](Right({ oauthCreated = Some(session); 1 }): Either[ru.tpu.project.core.domain.error.RepositoryError, Int])

      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.fromEither[IO](Right(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now)))): Either[ru.tpu.project.core.domain.error.RepositoryError, List[(UserId, OauthLongTermSession)]])

      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[ru.tpu.project.core.domain.error.RepositoryError, Option[OauthLongTermSession]])
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right({ updated = true; 1 }): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right({ roleCreated = true; 1 }): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right({ revoked += user; 1 }): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now)): Either[ru.tpu.project.core.domain.error.ClientError, OauthShortTermSession])
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B"))): Either[ru.tpu.project.core.domain.error.ClientError, ApiUserData])
      override def getStudentData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(Some(ApiStudentData(Course.First, School.ISHE, LimitedString.trust[0, 63]("G1")))): Either[ru.tpu.project.core.domain.error.ClientError, Option[ApiStudentData]])
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      assert(updated, "user should be updated")
      assert(roleCreated, "student role should be created")
      assert(oauthCreated.isDefined, "new long term session should be created")
      assert(revoked.isEmpty, "no sessions should be revoked on success")
    }
  }

  test("run should revoke all sessions if API refresh fails") {
    val now = Instant.now()
    val userId = UserId(999)

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.fromEither[IO](Right(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now)))): Either[RepositoryError, List[(UserId, OauthLongTermSession)]])
      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[OauthLongTermSession]])
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right({ revoked += user; 1 }): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked refresh failure (Uni API)"))
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B"))): Either[ru.tpu.project.core.domain.error.ClientError, ApiUserData])
      override def getStudentData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(None): Either[ru.tpu.project.core.domain.error.ClientError, Option[ApiStudentData]])
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      assert(revoked.contains(userId), "sessions should be revoked on refresh failure")
    }
  }

  test("run should revoke all sessions if getUserData fails") {
    val now = Instant.now()
    val userId = UserId(888)

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.fromEither[IO](Right(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now)))): Either[RepositoryError, List[(UserId, OauthLongTermSession)]])
      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[OauthLongTermSession]])
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right({ revoked += user; 1 }): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now)): Either[ru.tpu.project.core.domain.error.ClientError, OauthShortTermSession])
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.BadRequest("MOCK_BAD_REQUEST", "getUserData failed"))
      override def getStudentData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(None): Either[ru.tpu.project.core.domain.error.ClientError, Option[ApiStudentData]])
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      assert(revoked.contains(userId), "sessions should be revoked when getUserData fails")
    }
  }

  test("run should revoke all sessions if getStudentData fails") {
    val now = Instant.now()
    val userId = UserId(777)

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.fromEither[IO](Right(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now)))): Either[RepositoryError, List[(UserId, OauthLongTermSession)]])
      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[OauthLongTermSession]])
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right({ revoked += user; 1 }): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now)): Either[ru.tpu.project.core.domain.error.ClientError, OauthShortTermSession])
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B"))): Either[ru.tpu.project.core.domain.error.ClientError, ApiUserData])
      override def getStudentData(session: OauthShortTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.BadRequest("BAD_REQUEST", "getStudentData failed"))
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      assert(revoked.contains(userId), "sessions should be revoked when getStudentData fails")
    }
  }

  test("run should delete student role when no student data is returned") {
    val now = Instant.now()
    val userId = UserId(555)

    var roleDeleted = false
    var updated = false

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.fromEither[IO](Right(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now)))): Either[RepositoryError, List[(UserId, OauthLongTermSession)]])
      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[OauthLongTermSession]])

    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right({ updated = true; 1 }): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right({ roleDeleted = true; 1 }): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
    }

    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now)): Either[ru.tpu.project.core.domain.error.ClientError, OauthShortTermSession])
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B"))): Either[ru.tpu.project.core.domain.error.ClientError, ApiUserData])
      override def getStudentData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(None): Either[ru.tpu.project.core.domain.error.ClientError, Option[ApiStudentData]])
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      assert(updated, "user should be updated")
      assert(roleDeleted, "student role should be deleted when no student data is returned")
    }
  }

  test("run should handle empty session list gracefully") {
    val now = Instant.now()

    val fakeOauthSessionRepo = new OauthSessionRepository[IO] {
      override def create(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.fromEither[IO](Right(List.empty): Either[RepositoryError, List[(UserId, OauthLongTermSession)]])
      override def findLastByUserId(userId: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[OauthLongTermSession]])
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def find(u: UserId) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.user.User]])

      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(r: Role) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)

      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))

    }

    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.fromEither[IO](Right(None): Either[RepositoryError, Option[ru.tpu.project.core.domain.session.Session]])
      override def revokeAll(user: UserId) = EitherT.fromEither[IO](Right(1): Either[RepositoryError, Int])
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed("MOCK_AUTH_FAILED", "Mocked login failure (Uni API)"))
      override def refresh(session: OauthLongTermSession) = EitherT.fromEither[IO](Right(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now)): Either[ru.tpu.project.core.domain.error.ClientError, OauthShortTermSession])
      override def logout(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(()): Either[ru.tpu.project.core.domain.error.ClientError, Unit])
      override def getUserData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(ApiUserData(UserId(1), Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B"))): Either[ru.tpu.project.core.domain.error.ClientError, ApiUserData])
      override def getStudentData(session: OauthShortTermSession) = EitherT.fromEither[IO](Right(None): Either[ru.tpu.project.core.domain.error.ClientError, Option[ApiStudentData]])
    }

    val tokenEncryptor = new TokenEncryptor {
      override def encrypt(token: OAuthRefreshToken) = EncryptedOAuthRefreshToken(token.value)
      override def decrypt(encryptedToken: EncryptedOAuthRefreshToken) = OAuthRefreshToken(encryptedToken.value)
    }

    for {
      _ <- UpdateUserDataJob.run[IO](fakeOauthSessionRepo, fakeUserRepo, fakeSessionRepo, fakeUniApi, tokenEncryptor)
    } yield {
      // Should complete without errors
      assert(true, "job should handle empty session list gracefully")
    }
  }

end UpdateUserDataJobSpec
