package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.lists.LimitedList

import java.util.UUID
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.user.{User, UserId}
import ru.tpu.project.core.domain.user.roles.{Role, RoleObject, UserCapability}
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

class ProjectServiceSpec extends CatsEffectSuite, Stubs:

  val managerId = UserId(1)
  val hackerId = UserId(2)
  val testProjectId = ProjectId.unsafe("PRJFTEST")

  val reqMeta = ProjectMeta(
    title = SafeString.unsafe[1, 64]("Тестовый проект"),
    description = SafeString.unsafe[1, 512]("Описание")
  )
  val reqPrdMeta = StudyPrdMeta(
    problem = SafeString.unsafe[1, 500]("ДОБРО И ПОЗИТИВ"),
    goal = SafeString.unsafe[1, 500]("Цель"),
    mvp = LimitedList.unsafe[1, 5, SafeString[1, 100]](List(SafeString.unsafe[1, 100]("MVP")))
  )

  val createReq = CreateProjectRequest.StudyProjectRequest(
    ownerId = managerId,
    partnerId = ProjectPartnerId(UUID.randomUUID(), None),
    meta = reqMeta,
    prdMeta = reqPrdMeta
  )

  val mockUserRepo = new UserRepository[IO]:
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == managerId) EitherT.pure(Set(UserCapability.CanCreateProjects))
      else EitherT.pure(Set.empty)

    override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] = ???

    override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] = ???

    override def createOrUpdateRole[R <: Role](r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???

  test("createProject should assemble project with Pending status and save it"):
    val mockProjectRepo = new ProjectRepository[IO]:
      override def create(p: Project): EitherT[IO, RepositoryError, Project] =

        assertEquals(p.status, ProjectStatus.Pending)
        assertEquals(p.checkpoints.isEmpty, true)
        EitherT.pure(p)

      override def find(id: ProjectId): EitherT[IO, RepositoryError, Option[Project]] = ???

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.createProject(managerId, createReq).value.unsafeRunSync()

    result match
      case Right(response) =>
        assert(true)
      case Left(error) =>
        fail(s"Тест упал! Сервис вернул ошибку: $error")

  test("getProject should fail with PROJECT_NOT_FOUND if missing") {
    val mockProjectRepo = new ProjectRepository[IO]:
      override def create(p: Project): EitherT[IO, RepositoryError, Project] = ???
      override def find(id: ProjectId): EitherT[IO, RepositoryError, Option[Project]] =
        EitherT.pure(None) // Проекта нет

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.getProject(testProjectId).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(RepositoryError.NotFound(code, _)) => assertEquals(code, "PROJECT_NOT_FOUND")
      case _ => fail("Expected PROJECT_NOT_FOUND")
  }