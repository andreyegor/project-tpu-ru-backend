package ru.tpu.project.core.domain.project.role.application

import io.circe.parser.decode
import munit.FunSuite

class ProjectRoleApplicationStatusSpec extends FunSuite:
  test("decoder parses valid status") {
    val json = "\"approved\""

    assertEquals(
      decode[ProjectRoleApplicationStatus](json),
      Right(ProjectRoleApplicationStatus.Approved)
    )
  }

  test("decoder rejects invalid status") {
    val json = "\"not-a-status\""

    assert(
      decode[ProjectRoleApplicationStatus](json).isLeft,
      "Expected invalid status to fail decoding"
    )
  }
