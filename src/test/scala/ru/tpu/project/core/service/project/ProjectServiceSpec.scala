package ru.tpu.project.core.service.project

import cats.data.{EitherT, NonEmptyList}
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.project.CreateProjectPayload
import ru.tpu.project.core.algebra.repository.project.ProjectRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{RepositoryError, ValidationError}
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.checkpoint.{ProjectCheckpoint, ProjectCheckpointId, ProjectCheckpoints}
import ru.tpu.project.core.domain.project.role.{ProjectRole, ProjectRoleId, ProjectRoleMeta}
import ru.tpu.project.core.domain.project.tag.{ProjectTag, ProjectTagId}
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectUpdate
import ru.tpu.project.core.domain.skill.{Skill, SkillId}
import ru.tpu.project.core.domain.user.{User, UserId}
import ru.tpu.project.core.domain.user.roles.Role
import ru.tpu.project.core.domain.user.roles.RoleObject
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.domain.user.usecase.dto.DtoUserUpdate

import java.time.Instant
import java.time.LocalDate.now

class ProjectServiceSpec extends CatsEffectSuite, Stubs:

  val managerId: UserId = UserId(1)
  val hackerId: UserId = UserId(2)
  val testProjectId: ProjectId = ProjectId.unsafe("PRJFTEST")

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
    roles = Set(CreateProjectRolePayload(1, 1, ProjectRoleMeta(SafeString.unsafe[4, 64]("Менеджер"), SafeString.unsafe[4, 512]("Управляет проектом")), Set.empty)),
    tags = Set(ProjectTagId.random)
  )

  val oldRoleId = ProjectRoleId.random
  val keptRoleId = ProjectRoleId.random
  val oldTag = ProjectTag(ProjectTagId.random, SafeString.trust("СТАРЫЙ ТЕГ 123456"))
  val keptTag = ProjectTag(ProjectTagId.random, SafeString.trust("ОЧЕНЬ КРУТОЙ И КЛАССНЫЙ ТЕГ 987"))

  val javaSkill = Skill(SkillId.random, SafeString.trust("Java Spring"))
  val scalaSkill = Skill(SkillId.random, SafeString.trust("Scala Cats Effect"))
  val dbSkill = Skill(SkillId.random, SafeString.trust("Postgres"))
  // Имитация проекта, который уже лежит в БД
  val existingProject = StudyProject(
    id = testProjectId,
    ownerId = managerId,
    partner = ProjectPartnerId.apply(NanoId.random, None),
    status = ProjectStatus.Pending,
    checkpoints = ProjectCheckpoints(ProjectCheckpointId.random, name = SafeString.trust("chk_1"), checkpoints = List(ProjectCheckpoint(SafeString.trust("ЗАГОЛОВОК ЧЕКПОИНТА"), now))),
    roles = Set(
      ProjectRole.create(oldRoleId, 5, 1, Set.empty, Set(javaSkill, dbSkill), ProjectRoleMeta(SafeString.unsafe[4, 64]("Старая"), SafeString.unsafe[4, 512]("........."))).toOption.get,
      ProjectRole.create(keptRoleId, 3, 1, Set.empty, Set(scalaSkill, dbSkill), ProjectRoleMeta(SafeString.unsafe[4, 64]("Останется"), SafeString.unsafe[4, 512]("........"))).toOption.get
    ),
    tags = Set(oldTag, keptTag),
    meta = reqMeta,
    prdMeta = reqPrdMeta,
    createdAt = Instant.now(),
    editedAt = None,
    approvedAt = None
  )

  val mockUserRepo: UserRepository[IO] = new UserRepository[IO]:
    override def findCapabilities(u: UserId): EitherT[IO, RepositoryError, Set[UserCapability]] =
      if (u == managerId) EitherT.pure(Set(UserCapability.CanManageProjects, UserCapability.CanCreateProjects))
      else EitherT.pure(Set.empty)

    override def find(u: UserId): EitherT[IO, RepositoryError, Option[User]] = ???

    override def createOrUpdateRole[R <: ru.tpu.project.core.domain.user.roles.Role](r: ru.tpu.project.core.domain.user.roles.Role): EitherT[IO, RepositoryError, Int] = ???

    override def updateExcludedCapabilities(userId: UserId, excluded: Set[UserCapability]): EitherT[IO, RepositoryError, Int] = ???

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

      override def delete(id: ProjectId): EitherT[IO, RepositoryError, Unit] = ???

      override def getRolesByProjectId(id: ProjectId): EitherT[IO, RepositoryError, List[ProjectRole]] = ???

      override def updateProjectAggregated(projectId: ProjectId, updateDto: DtoProjectUpdate): EitherT[IO, RepositoryError, Unit] = ???

      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]): EitherT[IO, RepositoryError, Set[ProjectRoleId]] = ???

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.createProject(managerId, createReq).value.unsafeRunSync()

    result match
      case Right(project) =>
        assert(true)
      case Left(error) =>
        fail(s"Expected Right(Project), but got Left: $error")

  test("getProject should fail with PROJECT_NOT_FOUND if missing"):
    val mockProjectRepo = new ProjectRepository[IO]:
      override def create(p: CreateProjectPayload): EitherT[IO, RepositoryError, Unit] = ???

      override def find(id: ProjectId): EitherT[IO, RepositoryError, Option[Project]] =
        EitherT.pure(None)

      override def delete(id: ProjectId): EitherT[IO, RepositoryError, Unit] = ???

      override def getRolesByProjectId(id: ProjectId): EitherT[IO, RepositoryError, List[ProjectRole]] = ???

      override def updateProjectAggregated(projectId: ProjectId, updateDto: DtoProjectUpdate): EitherT[IO, RepositoryError, Unit] = ???

      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]): EitherT[IO, RepositoryError, Set[ProjectRoleId]] = ???

    val service = ProjectService.impl[IO](mockProjectRepo, mockUserRepo)
    val result = service.getProject(testProjectId).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(RepositoryError.NotFound(code, _)) => assertEquals(code, "PROJECT_NOT_FOUND")
      case _ => fail("Expected PROJECT_NOT_FOUND")

  test("updateProject should fail with ROLES_OCCUPIED if trying to delete a role that has users") {
    // В реквесте оставляем только keptRoleId. oldRoleId тут нет, значит сервис попытается его удалить.
    val updateReq = UpdateProjectRequest.Study(
      title = "New Title",
      description = "New Desc",
      problem = "P", goal = "G", mvp = List.empty,
      roles = List(
        RoleUpdateDto(roleId = Some(keptRoleId), placesCount = 10, minPlacesCount = 1, metaName = "Останется", metaDescription = "...")
      ),
      tagIds = Set(keptTag.tagId)
    )

    val repoMock = new ProjectRepository[IO]:
      override def find(id: ProjectId) = EitherT.pure(Some(existingProject))

      // oldRoleId занята юзером!
      override def getOccupiedRoles(roleIds: NonEmptyList[ProjectRoleId]) =
        EitherT.pure(Set(oldRoleId))

      override def updateProjectAggregated(projectId: ProjectId, dtoUpd: DtoProjectUpdate) =
        fail("Не должен был дойти до сохранения!")

      override def create(project: CreateProjectPayload): EitherT[IO, RepositoryError, Unit] = ???

      override def delete(id: ProjectId): EitherT[IO, RepositoryError, Unit] = ???

      override def getRolesByProjectId(id: ProjectId): EitherT[IO, RepositoryError, List[ProjectRole]] = ???

    val service = ProjectService.impl[IO](repoMock, mockUserRepo) // mockUserRepo должен выдавать права на апдейт

    val result = service.updateProject(managerId, testProjectId, updateReq).value.unsafeRunSync()

    assert(result.isLeft)
    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "ROLES_OCCUPIED")
      case _ => fail("Expected ROLES_OCCUPIED")
  }
