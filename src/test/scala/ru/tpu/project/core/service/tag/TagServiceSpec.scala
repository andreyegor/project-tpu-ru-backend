package ru.tpu.project.core.service.tag

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.tag.TagRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{RepositoryError, ValidationError}
import ru.tpu.project.core.domain.project.tag.{ProjectTag, ProjectTagId}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.{Role, RoleObject, UserCapability}
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class TagServiceSpec extends CatsEffectSuite, Stubs:

  val adminId: UserId = UserId(99)
  val hackerId: UserId = UserId(2)
  val testTagId: ProjectTagId = ProjectTagId.random

  val testTag = ProjectTag(
    tagId = testTagId,
    tagName = SafeString.unsafe[1, 64]("KFC")
  )

  val createReq = CreateTagRequest(tagName = "KFC")
  val updateReq = UpdateTagRequest(tagId = testTagId, tagName = "KFC")

  trait BaseMockUserRepository extends UserRepository[IO]:

    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == adminId) EitherT.pure(Set(UserCapability.CanEditTags))
      else EitherT.pure(Set.empty) // У остальных прав нет

    override def createOrUpdate(u: DtoUserUpdate) = ???
    override def find(u: UserId) = ???
    override def createOrUpdateRole[R <: ru.tpu.project.core.domain.user.roles.Role](r: ru.tpu.project.core.domain.user.roles.Role) = ???
    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = ???

  trait BaseMockTagRepository extends TagRepository[IO]:
    override def findAll(query: String, offset: Int, limit: Int): EitherT[IO, RepositoryError, List[ProjectTag]] = EitherT.pure(List(testTag))
    override def findById(id: ProjectTagId): EitherT[IO, RepositoryError, Option[ProjectTag]] = EitherT.pure(Some(testTag))
    override def create(tag: ProjectTag): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def update(tag: ProjectTag): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)
    override def delete(id: ProjectTagId): EitherT[IO, RepositoryError, Int] = EitherT.pure(1)

  test("createTag should succeed for user with CanEditTags"):
    val service = TagService.impl[IO](new BaseMockTagRepository {}, new BaseMockUserRepository {
      override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???
    })
    val result = service.createTag(adminId, createReq).value.unsafeRunSync()

    assert(result.isRight)

  test("createTag should fail with INSUFFICIENT_PERMISSIONS if user lacks capability"):
    val mockTagRepo = new BaseMockTagRepository:
      override def create(tag: ProjectTag): EitherT[IO, RepositoryError, Int] =
        fail("Не должен вызывать репозиторий, если нет прав!")

    val service = TagService.impl[IO](mockTagRepo, new BaseMockUserRepository {
      override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???
    })
    val result = service.createTag(hackerId, createReq).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected ValidationError.Invalid")

  test("findTag should return tag if it exists in DB"):
    val service = TagService.impl[IO](new BaseMockTagRepository {}, new BaseMockUserRepository {
      override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???
    })
    val result = service.findTag(testTagId).value.unsafeRunSync()

    assert(result.isRight)
    assertEquals(result.toOption.get.tagName.value, "KFC")

  test("findTag should fail with TAG_NOT_FOUND if tag does not exist"):
    val mockTagRepo = new BaseMockTagRepository:
      override def findById(id: ProjectTagId): EitherT[IO, RepositoryError, Option[ProjectTag]] =
        EitherT.pure(None) // Имитируем отсутствие в БД

    val service = TagService.impl[IO](mockTagRepo, new BaseMockUserRepository {
      override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???
    })
    val result = service.findTag(testTagId).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(err: RepositoryError.NotFound) => assertEquals(err.code, "TAG_NOT_FOUND")
      case _ => fail("Expected RepositoryError.NotFound")

  test("updateTag should fail with INSUFFICIENT_PERMISSIONS for unauthorized user") {
    val service = TagService.impl[IO](new BaseMockTagRepository {}, new BaseMockUserRepository {
      override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

      override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???
    })
    val result = service.updateTag(hackerId, updateReq).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected INSUFFICIENT_PERMISSIONS")
  }