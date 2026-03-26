package ru.tpu.project.core.domain.user.roles

//import io.circe.Decoder
import io.circe.Encoder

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

