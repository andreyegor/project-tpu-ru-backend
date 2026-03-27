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
    override def find(u: Set[UserId]): EitherT[IO, RepositoryError, Set[User]] = EitherT.pure(Set.empty)
    override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def getRoles(u: UserId): EitherT[IO, RepositoryError, Set[Role]] = EitherT.pure(Set.empty)
    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def findAllUserIds: EitherT[IO, RepositoryError, List[UserId]] = EitherT.pure(List.empty)
    override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] = EitherT.pure(None)

  test("getUserProfile should return full data for Student") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] =
        EitherT.pure(Some(mockStudent))

    val userService = UserService.impl[IO](repoMock)

    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        val studentRole = response.roles.collectFirst { case s: Student => s }
        assert(studentRole.isDefined)
        assertEquals(studentRole.get.course, Course.First)
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("getUserProfile should return data without student info for Default user") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser))
      override def getStudent(u: UserId): EitherT[IO, RepositoryError, Option[Student]] =
        EitherT.leftT(RepositoryError.NotFound("Student not found"))

    val userService = UserService.impl[IO](repoMock)
    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        val studentRole = response.roles.collectFirst { case s: Student => s }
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
