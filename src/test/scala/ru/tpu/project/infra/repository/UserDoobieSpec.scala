package ru.tpu.project.infra.repository

import ru.tpu.project.core.domain.user.roles.UserCapability

import munit.FunSuite

class UserDoobieSpec extends FunSuite {
  test("combineCapabilities respects excluded capabilities") {
    val roles = List("Default", "Student")
    val excluded = Set(UserCapability.CanReadStudentData)

    val result = UserDoobie.combineCapabilities(roles, excluded)

    assert(
      result.contains(UserCapability.CanApplyOnProjectRoles),
      "Student capability should be present when not excluded"
    )
    assert(
      result.contains(UserCapability.CanUpdateEmailByApi),
      "Default capability should remain available"
    )
    assert(
      !result.contains(UserCapability.CanReadStudentData),
      "Excluded capability should be removed from final set"
    )
  }
}
