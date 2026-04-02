package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserMeta
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.http.dto.UpdateProfileMetaRequest

class UserServiceSpec extends CatsEffectSuite:

  val mockUserId: UserId = UserId(1)

  val mockUser: User = User(
    userId = mockUserId,
    email = Email.unsafe("student@tpu.ru"),
    profilePicture = Option(LimitedString.unsafe[0, 2047]("https://example.com/pic11.jpg")), // Если profilePicture должен выглядеть так
    capabilities = Set.empty, // TODO добавить capabilities для тестов?
    roles = Set.empty[Role],
    meta = UserMeta(
      firstName = LimitedString.unsafe[1, 255]("Иван"),
      lastName = LimitedString.unsafe[1, 255]("Иванов"),
      bio = SafeString.unsafe[0, 511]("БИО"),
      skills = SafeString.unsafe[0, 255]("Scala"),
      experience = SafeString.unsafe[0, 255]("Нет")
    )
  )

  val mockStudent: Student = Student(
    userId = mockUserId,
    course = Course.First,
    school = School.ISHE,
    meta = StudentMeta(LimitedString.unsafe[0, 63]("8В11"))
  )

  // Базовый мок репозитория
  trait BaseMockUserRepository extends UserRepository[IO]:
    override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] = EitherT.pure(None)
    override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] = EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))
  test("getUserProfile should return full data for Student") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser.copy(roles = Set(mockStudent))))

    val userService = UserService.impl[IO](repoMock)

    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        val studentRole = response.roles.values.collectFirst { case s: Student => s }
        assert(studentRole.isDefined)
        assertEquals(studentRole.get.course, Course.First)
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("getUserProfile should return data without student info for Default user") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))

    val userService = UserService.impl[IO](repoMock)
    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        val studentRole = response.roles.values.collectFirst { case s: Student => s }
        assertEquals(studentRole, None)
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("getUserProfile should fail with NotFound when user doesn't exist") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(None)

    val userService = UserService.impl[IO](repoMock)
    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    assert(result.isLeft)

    result match
      case Left(err: RepositoryError.NotFound) => assert(true)
      case _ => fail("Expected RepositoryError.NotFound")
  }

  test("updateProfileMeta should update ONLY provided fields and keep old ones (PATCH semantics)") {

    // Обновляется только поле bio
    val newBio = SafeString.unsafe[0, 512]("Новая биография тестового пользователя! 12345")
    val updateReq = UpdateProfileMetaRequest(
      bio = Some(newBio),
      skills = None,
      experience = None
    )

    val repoMock = new BaseMockUserRepository:
      // Старые скиллы и опыт из mockUser
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))

      override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] =
        val metaToSave = u.meta.get

        // Новое поле должно обновиться
        assertEquals(metaToSave.bio, Some(newBio))
        // Старые поля должны остаться нетронутыми
        assertEquals(metaToSave.skills, Option(SafeString.trust[0, 256](mockUser.meta.skills.value)))
        assertEquals(metaToSave.experience, Option(SafeString.trust[0, 256](mockUser.meta.experience.value)))

        EitherT.pure(1)

    val userService = UserService.impl[IO](repoMock)
    val result = userService.updateProfileMeta(mockUserId, updateReq).value.unsafeRunSync()

    assert(result.isRight)
  }

  test("updateProfileMeta should update ALL fields if provided") {
    val newBio = SafeString.unsafe[0, 512]("Новое био")
    val newSkills = SafeString.unsafe[0, 256]("Новые скиллы")
    val newExp = SafeString.unsafe[0, 256]("Новый очень классный")

    val updateReq = UpdateProfileMetaRequest(
      bio = Some(newBio),
      skills = Some(newSkills),
      experience = Some(newExp)
    )

    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))

      override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] =
        val metaToSave = u.meta.get

        // ВСЕ поля должны быть новыми
        assertEquals(metaToSave.bio, Some(newBio))
        assertEquals(metaToSave.skills, Some(newSkills))
        assertEquals(metaToSave.experience, Some(newExp))

        EitherT.pure(1)

    val userService = UserService.impl[IO](repoMock)
    val result = userService.updateProfileMeta(mockUserId, updateReq).value.unsafeRunSync()

    assert(result.isRight)
  }

  test("updateProfileMeta should fail with NotFound if user doesn't exist") {
    val updateReq = UpdateProfileMetaRequest(bio = Some(SafeString.unsafe[0, 512]("Неважно")))

    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(None) // Юзера в базе нет

      override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] =
        fail("Этот метод вообще не должен был вызваться, так как юзер не найден!")

    val userService = UserService.impl[IO](repoMock)
    val result = userService.updateProfileMeta(mockUserId, updateReq).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(err: RepositoryError.NotFound) => assert(true)
      case _ => fail("Expected RepositoryError.NotFound")
  }

  test("updateProfileMeta should fail with MISSING_CAPABILITY if user lacks capability") {
    val updateReq = UpdateProfileMetaRequest(bio = Some(SafeString.unsafe[0, 512]("Hack")))

    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        EitherT.pure(Set.empty)

      override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] =
        fail("Не должен пытаться сохранить, если нет прав!")

    val userService = UserService.impl[IO](repoMock)
    val result = userService.updateProfileMeta(mockUserId, updateReq).value.unsafeRunSync()

    assert(result.isLeft)
  }
