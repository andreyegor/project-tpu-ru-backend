package ru.tpu.project.core.service.project

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.project.CreateProjectPayload
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.role.ProjectRoleMeta
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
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

  val createReq = CreateProjectRequest.CreateStudyProjectRequest(
    ownerId = managerId,
    partnerId = ProjectPartnerId(NanoId.unsafe("1234567890123456"), None),
    meta = reqMeta,
    prdMeta = reqPrdMeta,
    checkpoints = ProjectCheckpointId.unsafe("1234567890123456"),
    roles = Set(CreateProjectRolePayload(1, 1, ProjectRoleMeta(SafeString.unsafe[4, 64]("Менеджер"), SafeString.unsafe[4, 512]("Управляет проектом")), Set.empty))
  )

  val mockUserRepo = new UserRepository[IO]:
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == managerId) EitherT.pure(Set(UserCapability.CanCreateProjects))
      else EitherT.pure(Set.empty)

    override def find(u: UserId) = ???

    override def createOrUpdateRole[R <: ru.tpu.project.core.domain.user.roles.Role](r: ru.tpu.project.core.domain.user.roles.Role) = ???

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]) = ???

    override def createOrUpdate(u: DtoUserUpdate): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(r: Role): EitherT[IO, RepositoryError, Int] = ???

    override def deleteRole(userId: UserId, roleObject: RoleObject): EitherT[IO, RepositoryError, Int] = ???

  test("createProject should assemble project with Pending status, roles, and save it"):
    val mockProjectRepo = new ProjectRepository[IO]:
      override def create(p: CreateProjectPayload): EitherT[IO, RepositoryError, Unit] =
        assertEquals(p.status, ProjectStatus.Pending)
        assert(p.roles.nonEmpty, "Project must have roles created")
        assert(p.checkpoints.value.nonEmpty, "Project must have checkpoint")
        EitherT.pure(())

      override def find(id: ProjectId): EitherT[IO, RepositoryError, Option[Project]] = ???

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.createProject(managerId, createReq).value.unsafeRunSync()

    assert(result.isRight)

  test("getProject should fail with PROJECT_NOT_FOUND if missing"):
    val mockProjectRepo = new ProjectRepository[IO]:
      override def create(p: CreateProjectPayload): EitherT[IO, RepositoryError, Unit] = ???

      override def find(id: ProjectId): EitherT[IO, RepositoryError, Option[Project]] =
        EitherT.pure(None)

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.getProject(testProjectId).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(RepositoryError.NotFound(code, _)) => assertEquals(code, "PROJECT_NOT_FOUND")
      case _ => fail("Expected PROJECT_NOT_FOUND")
