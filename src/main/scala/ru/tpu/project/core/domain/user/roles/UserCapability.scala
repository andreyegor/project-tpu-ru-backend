package ru.tpu.project.core.domain.user.roles

import doobie.Meta
import io.circe.Encoder
import doobie.postgres.implicits.*

enum UserCapability:
  // User
  case CanUpdateEmailByApi
  case CanUpdateFullNameByApi
  case CanUpdateProfileDescription
  // Student
  case CanApplyOnProjectRoles

object UserCapability:
  given Encoder[UserCapability] = Encoder.encodeString.contramap[UserCapability](_.toString)

  given Meta[List[UserCapability]] =
    Meta[Array[String]]
      .imap(_.toList.map(UserCapability.valueOf))(
        _.map(_.toString).toArray
      )
