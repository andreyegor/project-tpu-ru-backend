package ru.tpu.project.core.service.user

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stub
import org.scalamock.stubs.Stubs

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.service.common.CheckCapabilities
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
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
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class UserServiceSpec extends CatsEffectSuite, Stubs:

  private val mockUserId: UserId = UserId(1)
  private val mockAdminId: UserId = UserId(99)

  private val mockUser: User = User(
    userId = mockUserId,
    email = Email.unsafe("student@tpu.ru"),
    profilePicture = Option(LimitedString.unsafe[0, 2047]("https://example.com/pic11.jpg")),
    capabilities = Set.empty,
    roles = Set.empty[Role],
    meta = UserMeta(
      firstName = LimitedString.unsafe[1, 255]("Иван"),
      lastName = LimitedString.unsafe[1, 255]("Иванов"),
      bio = SafeString.unsafe[0, 511]("БИО"),
      skills = SafeString.unsafe[0, 255]("Scala"),
      experience = SafeString.unsafe[0, 255]("Нет")
    )
  )

  private val mockStudent: Student = Student(
    userId = mockUserId,
    course = Course.First,
    school = School.ISHE,
    meta = StudentMeta(LimitedString.unsafe[0, 63]("8В11"))
  )

  private val mockAdminUser: User = mockUser.copy(
    userId = mockAdminId,
    capabilities = Set(UserCapability.CanManageRoles)
  )

  private def repoOk[A](value: A): EitherT[IO, RepositoryError, A] =
    EitherT.pure[IO, RepositoryError](value)

  private def expectRight[A](result: Either[AppError, A]): A =
    result.fold(
      error => fail(s"Expected Right but got Left: $error"),
      identity
    )

  private def assertInvalidCode(result: Either[AppError, ?], expectedCode: String): Unit =
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, expectedCode)
      case other => fail(s"Expected ValidationError.Invalid($expectedCode), got $other")

  final private class Env:
    val userRepo: Stub[UserRepository[IO]] = stub[UserRepository[IO]]
    val checkCapabilities: CheckCapabilities[IO] = CheckCapabilities.impl(userRepo)
    val service: UserService[IO] = UserService.impl[IO](userRepo, checkCapabilities)

    (userRepo.find(_: UserId)).returnsWith(repoOk(None))
    (userRepo.createOrUpdate(_: DtoUserUpdate)).returnsWith(repoOk(1))
    (userRepo.createOrUpdateRole(_: Role)).returnsWith(repoOk(1))
    (userRepo.deleteRole(_: Role)).returnsWith(repoOk(1))
    (userRepo.deleteRole(_: UserId, _: RoleObject)).returnsWith(repoOk(0))
    (userRepo.updateExcludedCapabilities(_: UserId, _: Set[UserCapability])).returnsWith(repoOk(1))
    (userRepo.findCapabilities(_: UserId)).returnsWith(repoOk(Set(UserCapability.CanUpdateProfileDescription)))

  test("getUserProfile should return full data for Student"):
    val env = new Env
    env.userRepo.find.returnsWith(repoOk(Some(mockUser.copy(roles = Set(mockStudent)))))

    env.service.getUserProfile(mockUserId).value.map { result =>
      val response = expectRight(result)
      assertEquals(response.userId, mockUserId)
      assert(response.roles.nonEmpty)
      assert(response.roles.keys.exists(_.toLowerCase.contains("student")))
    }

  test("getUserProfile should return data without student info for Default user"):
    val env = new Env
    env.userRepo.find.returnsWith(repoOk(Some(mockUser)))

    env.service.getUserProfile(mockUserId).value.map { result =>
      val response = expectRight(result)
      assertEquals(response.userId, mockUserId)
      assert(response.roles.keys.forall(!_.toLowerCase.contains("student")))
    }

  test("getUserProfile should fail with NotFound when user doesn't exist"):
    val env = new Env
    env.userRepo.find.returnsWith(repoOk(None))

    env.service.getUserProfile(mockUserId).value.map { result =>
      assert(result.left.exists(_.isInstanceOf[RepositoryError.NotFound]))
    }

  test("updateProfileMeta should update ONLY provided fields and keep old ones (PATCH semantics)"):
    val env = new Env
    val newBio = SafeString.unsafe[0, 512]("Новая биография тестового пользователя! 12345")
    val updateReq = UpdateProfileMetaRequest(bio = Some(newBio), skills = None, experience = None)

    env.userRepo.find.returnsWith(repoOk(Some(mockUser)))

    env.service.updateProfileMeta(mockUserId, updateReq).value.map { result =>
      assert(result.isRight)

      val savedMeta = env.userRepo.createOrUpdate.calls.lastOption
        .flatMap(_.meta)
        .getOrElse(fail("Expected update payload to be sent to repository"))

      assertEquals(savedMeta.bio, Some(newBio))
      assertEquals(savedMeta.skills, Option(SafeString.trust[0, 256](mockUser.meta.skills.value)))
      assertEquals(savedMeta.experience, Option(SafeString.trust[0, 256](mockUser.meta.experience.value)))
    }

  test("updateProfileMeta should update ALL fields if provided"):
    val env = new Env
    val newBio = SafeString.unsafe[0, 512]("Новое био")
    val newSkills = SafeString.unsafe[0, 256]("Новые скиллы")
    val newExp = SafeString.unsafe[0, 256]("Новый очень классный опыт")

    val updateReq = UpdateProfileMetaRequest(
      bio = Some(newBio),
      skills = Some(newSkills),
      experience = Some(newExp)
    )

    env.userRepo.find.returnsWith(repoOk(Some(mockUser)))

    env.service.updateProfileMeta(mockUserId, updateReq).value.map { result =>
      assert(result.isRight)

      val savedMeta = env.userRepo.createOrUpdate.calls.lastOption
        .flatMap(_.meta)
        .getOrElse(fail("Expected update payload to be sent to repository"))

      assertEquals(savedMeta.bio, Some(newBio))
      assertEquals(savedMeta.skills, Some(newSkills))
      assertEquals(savedMeta.experience, Some(newExp))
    }

  test("updateProfileMeta should fail with NotFound if user doesn't exist"):
    val env = new Env
    val updateReq = UpdateProfileMetaRequest(bio = Some(SafeString.unsafe[0, 512]("Неважно")))

    env.userRepo.find.returnsWith(repoOk(None))

    env.service.updateProfileMeta(mockUserId, updateReq).value.map { result =>
      assert(result.left.exists(_.isInstanceOf[RepositoryError.NotFound]))
    }

  test("updateProfileMeta should fail with INSUFFICIENT_PERMISSIONS if user lacks capability"):
    val env = new Env
    val updateReq = UpdateProfileMetaRequest(bio = Some(SafeString.unsafe[0, 512]("Hack")))

    env.userRepo.find.returnsWith(repoOk(Some(mockUser)))
    env.userRepo.findCapabilities.returnsWith(repoOk(Set.empty))

    env.service.updateProfileMeta(mockUserId, updateReq).value.map { result =>
      assertInvalidCode(result, "INSUFFICIENT_PERMISSIONS")
    }

  test("assignRole should successfully assign role if admin has CanManageRoles"):
    val env = new Env

    env.userRepo.findCapabilities.returns:
      case `mockAdminId` => repoOk(Set(UserCapability.CanManageRoles))
      case _ => repoOk(Set.empty)
    env.userRepo.find.returns:
      case `mockUserId` => repoOk(Some(mockUser))
      case _ => repoOk(None)

    env.service.assignRole(mockAdminId, Teacher(mockUserId)).value.map { result =>
      assert(result.isRight)
    }

  test("assignRole should fail with INSUFFICIENT_PERMISSIONS if admin lacks CanManageRoles"):
    val env = new Env

    env.userRepo.findCapabilities.returnsWith(repoOk(Set.empty))

    env.service.assignRole(mockAdminId, Teacher(mockUserId)).value.map { result =>
      assertInvalidCode(result, "INSUFFICIENT_PERMISSIONS")
    }

  test("assignRole should fail with AUTO_MANAGED if trying to assign student manually"):
    val env = new Env

    env.service.assignRole(mockAdminId, mockStudent).value.map { result =>
      assertInvalidCode(result, "AUTO_MANAGED")
    }

  test("revokeRole should successfully revoke role from another user"):
    val env = new Env

    env.userRepo.findCapabilities.returns:
      case `mockAdminId` => repoOk(Set(UserCapability.CanManageRoles))
      case _ => repoOk(Set.empty)
    env.userRepo.find.returns:
      case `mockUserId` => repoOk(Some(mockUser))
      case _ => repoOk(None)

    env.service.revokeRole(mockAdminId, mockUserId, Teacher).value.map { result =>
      assert(result.isRight)
    }

  test("revokeRole should fail with ADMIN_SUICIDE if admin tries to revoke their own admin role"):
    val env = new Env

    env.userRepo.findCapabilities.returnsWith(repoOk(Set(UserCapability.CanManageRoles)))
    env.userRepo.find.returnsWith(repoOk(Some(mockAdminUser)))

    env.service.revokeRole(mockAdminId, mockAdminId, Admin).value.map { result =>
      assertInvalidCode(result, "ADMIN_SUICIDE")
    }

  test("revokeRole should allow admin to revoke own non-admin roles"):
    val env = new Env

    env.userRepo.findCapabilities.returnsWith(repoOk(Set(UserCapability.CanManageRoles)))
    env.userRepo.find.returnsWith(repoOk(Some(mockAdminUser)))

    env.service.revokeRole(mockAdminId, mockAdminId, Curator).value.map { result =>
      assert(result.isRight)
    }
