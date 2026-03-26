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
        EitherT.rightT { oauthCreated = Some(session); 1 }

      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)

      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.rightT(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now))))

      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT { updated = true; 1 }
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT { roleCreated = true; 1 }
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT(1)
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT { revoked += user; 1 }
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.rightT(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now))
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.rightT(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B")))
      override def getStudentData(session: OauthShortTermSession) = EitherT.rightT(Some(ApiStudentData(Course.First, School.ISHE, LimitedString.trust[0, 63]("G1"))))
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
      override def create(session: OauthLongTermSession) = EitherT.rightT(1)
      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.rightT(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now))))
      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT(1)
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT(1)
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT(1)
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)

    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT { revoked += user; 1 }
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.rightT(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B")))
      override def getStudentData(session: OauthShortTermSession) = EitherT.rightT(None)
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
      override def create(session: OauthLongTermSession) = EitherT.rightT(1)
      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.rightT(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now))))
      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT(1)
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT(1)
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT(1)
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT { revoked += user; 1 }
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.rightT(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now))
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.BadRequest("getUserData failed"))
      override def getStudentData(session: OauthShortTermSession) = EitherT.rightT(None)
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
      override def create(session: OauthLongTermSession) = EitherT.rightT(1)
      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.rightT(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now))))
      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT(1)
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT(1)
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT(1)
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)
    }

    val revoked = scala.collection.mutable.ListBuffer.empty[UserId]
    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT { revoked += user; 1 }
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.rightT(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now))
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.rightT(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B")))
      override def getStudentData(session: OauthShortTermSession) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.BadRequest("getStudentData failed"))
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
      override def create(session: OauthLongTermSession) = EitherT.rightT(1)
      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) =
        EitherT.rightT(List((userId, OauthLongTermSession.create(userId, EncryptedOAuthRefreshToken("old"), now))))
      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)

    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT { updated = true; 1 }
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT(1)
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT { roleDeleted = true; 1 }
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)
    }

    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT(1)
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.rightT(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now))
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.rightT(ApiUserData(userId, Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B")))
      override def getStudentData(session: OauthShortTermSession) = EitherT.rightT(None)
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
      override def create(session: OauthLongTermSession) = EitherT.rightT(1)
      override def findLastActiveAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def findNewestOlderThanAndRevoke(days: Long, nowArg: Instant) = EitherT.rightT(List.empty)
      override def findLastByUserId(userId: UserId) = EitherT.rightT(None)
    }

    val fakeUserRepo = new UserRepository[IO] {
      override def createOrUpdate(u: DtoUserUpdate) = EitherT.rightT(1)
      override def find(u: UserId) = EitherT.rightT(None)
      override def find(u: Set[UserId]) = EitherT.rightT(Set.empty)
      override def createOrUpdateRole[R <: Role](r: Role) = EitherT.rightT(1)
      override def deleteRole[R <: Role](u: UserId) = EitherT.rightT(1)
      override def getRole[R <: Role](u: UserId) = EitherT.leftT(RepositoryError.NotFound())
      override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = EitherT.rightT(1)
      override def findAllUserIds = EitherT.rightT(List.empty)
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.rightT(None)
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)
    }

    val fakeSessionRepo = new SessionRepository[IO] {
      override def create(session: ru.tpu.project.core.domain.session.Session) = EitherT.rightT(1)
      override def findAndRevoke(hash: ru.tpu.project.core.domain.session.SessionRefreshTokenHash) = EitherT.rightT(None)
      override def revokeAll(user: UserId) = EitherT.rightT(1)
    }

    val fakeUniApi = new UniversityApi[IO] {
      override def login(code: String, codeVerifier: String) = EitherT.leftT(ru.tpu.project.core.domain.error.ClientError.AuthFailed())
      override def refresh(session: OauthLongTermSession) = EitherT.rightT(OauthShortTermSession.create(OAuthAccessToken("a"), OAuthRefreshToken("r"), now))
      override def logout(session: OauthShortTermSession) = EitherT.rightT(())
      override def getUserData(session: OauthShortTermSession) = EitherT.rightT(ApiUserData(UserId(1), Email.trust("u@t.ru"), Some(LimitedString.trust[0, 2047]("pururu")), LimitedString.trust[1, 128]("A"), LimitedString.trust[1, 128]("B")))
      override def getStudentData(session: OauthShortTermSession) = EitherT.rightT(None)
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
