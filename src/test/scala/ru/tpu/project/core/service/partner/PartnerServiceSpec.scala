package ru.tpu.project.core.service.partner

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.partner.PartnerRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{RepositoryError, ValidationError}
import ru.tpu.project.core.domain.partner.{ProjectPartner, ProjectPartnerId}
import ru.tpu.project.core.domain.user.{User, UserId}
import ru.tpu.project.core.domain.user.roles.{Role, RoleObject, UserCapability}
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

import java.util.UUID

class PartnerServiceSpec extends CatsEffectSuite, Stubs:
  val adminId: UserId = UserId(99)
  val hackerId: UserId = UserId(2)
  val testPartnerId: UUID = UUID.randomUUID()

  val createReq = CreatePartnerRequest(
    name = "Yandex",
    profilePicture = None
  )

  val dbPartner = ProjectPartner(
    projectPartnerId = ProjectPartnerId(testPartnerId, None),
    name = SafeString.unsafe[0, 127]("Yandex"),
    profilePicture = None
  )

  val mockUserRepo: UserRepository[IO] = new UserRepository[IO]:
    // только метод findCapabilities, остальные можно не реализовывать
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == adminId) EitherT.pure(Set(UserCapability.CanManagePartners))
      else EitherT.pure(Set.empty) // Пользователь без прав

    override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] = ???

    override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] = ???

    override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???


  test("createPartner should successfully create partner if user has CanManagePartners capability"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def findAll(): EitherT[IO, RepositoryError, List[ProjectPartner]] = ???

      override def createOrUpdate(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] =
        EitherT.pure(p)

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)

    val result = service.upsertPartner(adminId, createReq).value.unsafeRunSync()

    assert(result.isRight)
    result match
      case Right(response) =>
        assertEquals(response.name, "Yandex")
        assertEquals(response.profilePicture, None)
        assert(response.id != null)
      case Left(_) => fail("Should be Right")

  test("createPartner should fail with INSUFFICIENT_PERMISSIONS if user lacks capability"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def findAll(): EitherT[IO, RepositoryError, List[ProjectPartner]] = ???

      override def createOrUpdate(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] =
        fail("Не должен вызывать репозиторий, если нет прав!")

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)

    val result = service.upsertPartner(hackerId, createReq).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) =>
        assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected ValidationError.Invalid")

  test("findAll should return mapped list of PartnerResponse"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def findAll(): EitherT[IO, RepositoryError, List[ProjectPartner]] =
        EitherT.pure(List(dbPartner))

      override def createOrUpdate(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] = ???

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)

    val result = service.findAll.value.unsafeRunSync()

    assert(result.isRight)
    result match
      case Right(list) =>
        assertEquals(list.size, 1)
        assertEquals(list.head.id, testPartnerId)
        assertEquals(list.head.name, "Yandex")
      case Left(_) => fail("Should be Right")
