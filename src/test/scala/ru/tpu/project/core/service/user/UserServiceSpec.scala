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
import ru.tpu.project.core.domain.user.roles.RoleName
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class UserServiceSpec extends CatsEffectSuite:

  val mockUserId: UserId = UserId(1)

  val mockUser: User = User(
    userId = mockUserId,
    email = Email.unsafe("student@tpu.ru"),
    profilePicture = Option(LimitedString.unsafe[0, 2047]("https://example.com/pic11.jpg")), // Если profilePicture должен выглядеть так
    capabilities = Set.empty, // TODO добавить capabilities для тестов?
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
    override def find(u: Set[UserId]): EitherT[IO, RepositoryError, Set[User]] = EitherT.pure(Set.empty)
    override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def deleteRole[R <: Role](u: UserId): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def getRole[R <: Role](u: UserId): EitherT[IO, RepositoryError, R] = EitherT.leftT(RepositoryError.NotFound())
    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def findAllUserIds: EitherT[IO, RepositoryError, List[UserId]] = EitherT.pure(List.empty)
    override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.pure(None)
    override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] = EitherT.pure(Set.empty)

  test("getUserProfile should return full data for Student") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] =
        EitherT.pure(Set(RoleName.Student, RoleName.Default))
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] =
        EitherT.pure(Some(mockStudent))

    val userService = UserService.impl[IO](repoMock)

    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        assertEquals(response.roles.contains(RoleName.Student), true)
        assert(response.student.isDefined)
        assertEquals(response.student.get.course, Course.First)
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("getUserProfile should return data without student info for Default user") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))
      override def getUserRoles(userId: UserId): EitherT[IO, RepositoryError, Set[RoleName]] =
        EitherT.pure(Set(RoleName.Default))

      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] =
        EitherT.leftT(RepositoryError.NotFound("Этот метод не должен был вызываться!"))

    val userService = UserService.impl[IO](repoMock)
    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        assertEquals(response.roles.contains(RoleName.Student), false)
        assertEquals(response.student, None) // У default поля быть не должно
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
