package ru.tpu.project.core.service.checkpoint

import cats.data.EitherT
import cats.effect.IO
import munit.CatsEffectSuite
import org.scalamock.stubs.Stubs

import java.time.LocalDate

import ru.tpu.project.core.algebra.repository.checkpoint.CheckpointRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoint
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpointId
import ru.tpu.project.core.domain.project.checkpoint.ProjectCheckpoints
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

class CheckpointServiceSpec extends CatsEffectSuite, Stubs:

  val adminId: UserId = UserId(1)
  val hackerId: UserId = UserId(2)
  val testCheckpointId: ProjectCheckpointId = ProjectCheckpointId.unsafe("1234567890123456")
  val testName = "Спринт 1"

  val testItems: List[ProjectCheckpoint] = List(
    ProjectCheckpoint(SafeString.trust("Задача 1"), LocalDate.of(2026, 6, 1))
  )

  val testCheckpoints: ProjectCheckpoints = ProjectCheckpoints(
    id = testCheckpointId,
    name = SafeString.trust(testName),
    checkpoints = testItems
  )

  val mockCheckCapabilities = new CheckCapabilities[IO]:
    def find(u: UserId) = EitherT.pure(if u == adminId then Set(UserCapability.CanEditCheckpoints) else Set.empty)
    def isSubset(u: UserId, caps: Set[UserCapability]) = find(u).map(c => caps.subsetOf(c))
    def subsetOrError(u: UserId, caps: Set[UserCapability]) =
      isSubset(u, caps).flatMap(b => EitherT.cond(b, (), ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to do this."): AppError))

  test("create should return checkpoint ID if user has CanEditCheckpoints"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]): EitherT[IO, RepositoryError, ProjectCheckpointId] =
        assertEquals(name, testName)
        EitherT.pure(testCheckpointId)
      override def get(id: ProjectCheckpointId) = ???
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.create(adminId, testName, testItems).value.unsafeRunSync()

    result match
      case Right(id) => assert(id.checkpointId.value.nonEmpty)
      case Left(err) => fail(s"Expected Right, but got Left: $err")

  test("create should fail with MISSING_CAPABILITY if user lacks permission"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]) =
        fail("Репозиторий не должен вызываться, если нет прав!")
      override def get(id: ProjectCheckpointId) = ???
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.create(hackerId, testName, testItems).value.unsafeRunSync()

    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected MISSING_CAPABILITY")

  test("get should return ProjectCheckpoints if found"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def get(id: ProjectCheckpointId): EitherT[IO, RepositoryError, Option[ProjectCheckpoints]] =
        EitherT.pure(Some(testCheckpoints))
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.get(testCheckpointId).value.unsafeRunSync()

    result match
      case Right(cp) =>
        assertEquals(cp.id, testCheckpointId)
        assertEquals(cp.name.value, testName)
      case Left(err) => fail(s"Expected Right, but got Left: $err")

  test("get should fail with CHECKPOINT_NOT_FOUND if missing"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def get(id: ProjectCheckpointId): EitherT[IO, RepositoryError, Option[ProjectCheckpoints]] =
        EitherT.pure(None)
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.get(testCheckpointId).value.unsafeRunSync()

    result match
      case Left(RepositoryError.NotFound(code, _)) => assertEquals(code, "CHECKPOINT_NOT_FOUND")
      case _ => fail("Expected CHECKPOINT_NOT_FOUND")

  test("update should succeed if user has CanEditCheckpoints"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def get(id: ProjectCheckpointId) = ???
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]): EitherT[IO, RepositoryError, Int] =
        assertEquals(name, testName)
        EitherT.pure(1)
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.update(adminId, testCheckpointId, testName, testItems).value.unsafeRunSync()

    assert(result.isRight)

  test("update should fail with MISSING_CAPABILITY if user lacks permission"):
    val mockRepo = new CheckpointRepository[IO]:
      override def create(name: String, checkpoints: List[ProjectCheckpoint]) = ???
      override def get(id: ProjectCheckpointId) = ???
      override def findAll(offset: Int, limit: Int) = ???
      override def update(id: ProjectCheckpointId, name: String, checkpoints: List[ProjectCheckpoint]) =
        fail("Репозиторий не должен вызываться, если нет прав!")
      override def delete(id: ProjectCheckpointId) = ???

    val service = CheckpointService.impl[IO](mockRepo, mockCheckCapabilities)
    val result = service.update(hackerId, testCheckpointId, testName, testItems).value.unsafeRunSync()

    result match
      case Left(ValidationError.Invalid(code, _)) => assertEquals(code, "INSUFFICIENT_PERMISSIONS")
      case _ => fail("Expected MISSING_CAPABILITY")
