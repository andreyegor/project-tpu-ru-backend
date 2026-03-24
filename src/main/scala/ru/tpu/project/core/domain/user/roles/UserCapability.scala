package ru.tpu.project.core.domain.user.roles

import io.circe.{Decoder, Encoder}

enum UserCapability:
  // User
  case CanUpdateEmailByApi
  case CanUpdateFullNameByApi
  case CanUpdateProfileDescription
  // Student
  case CanReadStudentData
  case CanApplyOnProjectRoles


object UserCapability:
  given Encoder[UserCapability] = Encoder.encodeString.contramap[UserCapability](_.toString)

  given Decoder[UserCapability] = Decoder.decodeString.emap { str =>
    scala.util.Try(UserCapability.valueOf(str))
      .toEither
      .left.map(_ => s"Unknown UserCapability: $str")
  }