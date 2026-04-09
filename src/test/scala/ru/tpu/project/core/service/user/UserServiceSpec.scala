package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.user.User
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.UserMeta
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.roles.admin.Admin
import ru.tpu.project.core.domain.user.roles.curator.Curator
import ru.tpu.project.core.domain.user.roles.student.Course
import ru.tpu.project.core.domain.user.roles.student.School
import ru.tpu.project.core.domain.user.roles.student.Student
import ru.tpu.project.core.domain.user.roles.student.StudentMeta
import ru.tpu.project.core.domain.user.roles.teacher.Teacher
import ru.tpu.project.core.domain.user.roles.usecase.http.RoleResponceUpdate
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate
import ru.tpu.project.core.domain.user.usecase.http.UpdateProfileMetaRequest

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
    override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = EitherT.pure(0)
    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] = EitherT.pure(Set(UserCapability.CanUpdateProfileDescription))

  // getUserProfile
  test("getUserProfile should return full data for Student") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        EitherT.pure(Some(mockUser.copy(roles = Set(mockStudent))))

    val userService = UserService.impl[IO](repoMock)

    val result = userService.getUserProfile(mockUserId).value.unsafeRunSync()

    result match
      case Right(response) =>
        assertEquals(response.userId, mockUserId)
        val studentRole = response.roles.values.collectFirst { case s: RoleResponceUpdate.StudentUseCase => s }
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
        val studentRole = response.roles.values.collectFirst { case s: RoleResponceUpdate.StudentUseCase => s }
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

  // updateProfileMeta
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
  val mockAdminId: UserId = UserId(99)
  val mockAdminUser: User = mockUser.copy(
    userId = mockAdminId,
    capabilities = Set(UserCapability.CanManageRoles)
  )

  // assignRole
  test("assignRole should successfully assign role if admin has CanManageRoles") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) EitherT.pure(Some(mockAdminUser))
        else if (u == mockUserId) EitherT.pure(Some(mockUser))
        else EitherT.pure(None)

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        if (u == mockAdminId) EitherT.pure(Set(UserCapability.CanManageRoles))
        else EitherT.pure(Set.empty)

    val userService = UserService.impl[IO](repoMock)
    val result = userService.assignRole(mockAdminId, Teacher(mockUserId, Set(School.ISHE))).value.unsafeRunSync()

    assert(result.isRight)
  }

  test("assignRole should fail with INSUFFICIENT_PERMISSIONS if admin lacks CanManageRoles") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) {
          val adminWithoutRights = mockAdminUser.copy(capabilities = Set.empty)
          EitherT.pure(Some(adminWithoutRights))
        } else if (u == mockUserId) EitherT.pure(Some(mockUser))
        else EitherT.pure(None)

      override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] =
        fail("Не должен пытаться сохранить роль, если нет прав!")

    val userService = UserService.impl[IO](repoMock)
    val result = userService.assignRole(mockAdminId, Teacher(mockUserId, Set(School.ISHE))).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected ValidationError.Invalid(INSUFFICIENT_PERMISSIONS)")
  }

  test("assignRole should fail with AUTO_MANAGED if trying to assign 'student' manually") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) EitherT.pure(Some(mockAdminUser))
        else if (u == mockUserId) EitherT.pure(Some(mockUser))
        else EitherT.pure(None)

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        if (u == mockAdminId) EitherT.pure(Set(UserCapability.CanManageRoles))
        else EitherT.pure(Set.empty)

      override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] =
        fail("Не должен пытаться сохранить автоматическую роль!")

    val userService = UserService.impl[IO](repoMock)
    val result = userService.assignRole(mockAdminId, mockStudent).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "AUTO_MANAGED")
      case _ => fail("Expected ValidationError.Invalid(AUTO_MANAGED)")
  }

  // revokeRole
  test("revokeRole should successfully revoke role from another user") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) EitherT.pure(Some(mockAdminUser))
        else if (u == mockUserId) EitherT.pure(Some(mockUser))
        else EitherT.pure(None)

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        if (u == mockAdminId) EitherT.pure(Set(UserCapability.CanManageRoles))
        else EitherT.pure(Set.empty)

    val userService = UserService.impl[IO](repoMock)
    val result = userService.revokeRole(mockAdminId, mockUserId, Teacher).value.unsafeRunSync()

    assert(result.isRight)
  }

  test("revokeRole should fail with ADMIN_SUICIDE if admin tries to revoke their own 'admin' role") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) EitherT.pure(Some(mockAdminUser))
        else EitherT.pure(None)

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        if (u == mockAdminId) EitherT.pure(Set(UserCapability.CanManageRoles))
        else EitherT.pure(Set.empty)

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] =
        fail("Не должен пытаться удалить роль при попытке самоувольнения!")

    val userService = UserService.impl[IO](repoMock)

    val result = userService.revokeRole(mockAdminId, mockAdminId, Admin).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "ADMIN_SUICIDE")
      case _ => fail("Expected ValidationError.Invalid(ADMIN_SUICIDE)")
  }

  test("revokeRole should allow admin to revoke their OWN non-admin roles (e.g., 'teacher')") {
    val repoMock = new BaseMockUserRepository:
      override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] =
        if (u == mockAdminId) EitherT.pure(Some(mockAdminUser))
        else EitherT.pure(None)

      override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
        if (u == mockAdminId) EitherT.pure(Set(UserCapability.CanManageRoles))
        else EitherT.pure(Set.empty)

    val userService = UserService.impl[IO](repoMock)

    val result = userService.revokeRole(mockAdminId, mockAdminId, Curator).value.unsafeRunSync()

    // Должно быть Right (успех), так как суицидом считается только удаление 'admin'
    assert(result.isRight)
  }
