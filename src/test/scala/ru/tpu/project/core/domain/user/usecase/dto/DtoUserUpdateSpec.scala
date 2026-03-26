package ru.tpu.project.core.domain.user.usecase.dto

import munit.FunSuite

import ru.tpu.project.core.domain.common.strings.Email
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.uniapi.ApiUserData
import ru.tpu.project.core.domain.user.UserId

class DtoUserUpdateSpec extends FunSuite:
  test("fromApiUserData maps fields to DTO") {
    val apiUserData = ApiUserData(
      UserId(42),
      Email.trust("user@example.com"),
      Some(LimitedString.trust[0, 2047]("https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQS9h4zxHYUJbMaRIyU_mZrwfEeBaGHuV-Cyw&s")),
      LimitedString.trust[1, 128]("Alice"),
      LimitedString.trust[1, 128]("Smith")
    )

    val dto = DtoUserUpdate.fromApiUserData(apiUserData)

    assertEquals(dto.userID, UserId(42))
    assertEquals(dto.email.map(_.toString), Some("user@example.com"))
    assertEquals(dto.meta.flatMap(_.firstName).map(_.value), Some("Alice"))
    assertEquals(dto.meta.flatMap(_.lastName).map(_.value), Some("Smith"))
  }
