package ru.tpu.project.core.domain.user.roles

enum UserCapability:
  // User
  case CanUpdateEmailByApi
  case CanUpdateFullNameByApi
  case CanUpdateProfileDescription
  // Student
  case CanReadStudentData
  case CanApplyOnProjectRoles
