package ru.tpu.project.core.service.partner

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.partner.PartnerRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.partner.ProjectPartner
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class PartnerServiceSpec extends CatsEffectSuite, Stubs:
  val adminId: UserId = UserId(99)
  val hackerId: UserId = UserId(2)
  val testPartnerIdStr = "1234567890123456"
  val testPartnerId: ProjectPartnerId = ProjectPartnerId(NanoId.unsafe(testPartnerIdStr), None)

  val createReq = CreatePartnerRequest(
    name = SafeString.trust("Yandex"),
    profilePicture = None
  )

  val dbPartner = ProjectPartner(
    projectPartnerId = testPartnerId,
    name = SafeString.unsafe[0, 127]("Yandex"),
    profilePicture = None
  )

  val mockUserRepo = new UserRepository[IO]:
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == adminId) EitherT.pure(Set(UserCapability.CanManagePartners))
      else EitherT.pure(Set.empty) // У хакера прав нет

    // Заглушки для компилятора
    override def createOrUpdate(u: DtoUserUpdate) = ???

    override def find(u: UserId) = ???

    override def createOrUpdateRole[R <: Role](r: Role) = ???

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = ???

    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???

  test("createPartner should successfully create partner and return ID if user has CanManagePartners"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def create(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] =
        EitherT.pure(p) // Успешно сохранили

      override def find(id: NanoId[16]): EitherT[IO, RepositoryError, Option[ProjectPartner]] = ???

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)
    val result = service.createPartner(adminId, createReq).value.unsafeRunSync()

    result match
      case Right(response) =>
        // Проверяем, что вернулся именно CreatePartnerResponse и ID не пустой
        assert(response.id.value.nonEmpty)
      case Left(err) => fail(s"Expected Right, but got Left: $err")

  test("createPartner should fail with INSUFFICIENT_PERMISSIONS if user lacks capability"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def create(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] =
        fail("Репозиторий не должен вызываться, если нет прав!")

      override def find(id: NanoId[16]): EitherT[IO, RepositoryError, Option[ProjectPartner]] = ???

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)
    val result = service.createPartner(hackerId, createReq).value.unsafeRunSync()

    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected INSUFFICIENT_PERMISSIONS")

  test("getPartner should return PartnerResponse if partner exists"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def create(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] = ???

      override def find(id: NanoId[16]): EitherT[IO, RepositoryError, Option[ProjectPartner]] =
        if (id == testPartnerId.value) EitherT.pure(Some(dbPartner))
        else EitherT.pure(None)

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)
    val result = service.getPartner(testPartnerId.value).value.unsafeRunSync()

    result match
      case Right(response) =>
        // Проверяем, что маппинг в PartnerResponse прошел успешно
        assertEquals(response.id.value.value, testPartnerIdStr)
        assertEquals(response.name.value, "Yandex")
        assertEquals(response.profilePicture, None)
      case Left(err) => fail(s"Expected Right, but got Left: $err")

  test("getPartner should fail with PARTNER_NOT_FOUND if partner does not exist"):
    val mockPartnerRepo = new PartnerRepository[IO]:
      override def create(p: ProjectPartner): EitherT[IO, RepositoryError, ProjectPartner] = ???

      override def find(id: NanoId[16]): EitherT[IO, RepositoryError, Option[ProjectPartner]] = EitherT.pure(None)

    val service = PartnerService.impl[IO](mockPartnerRepo, mockUserRepo)
    val fakeId = ProjectPartnerId(NanoId.unsafe("0000000000000000"), None)
    val result = service.getPartner(fakeId.value).value.unsafeRunSync()

    result match
      case Left(RepositoryError.NotFound(code, _)) => assertEquals(code, "PARTNER_NOT_FOUND")
      case _ => fail("Expected PARTNER_NOT_FOUND")
