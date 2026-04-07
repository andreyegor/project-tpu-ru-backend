package ru.tpu.project.core.domain.user.roles

enum RoleName(val name: String):
  // Я пишу роли с большой буквы, т.к. это соответствует названиям ролей в БД
  case Admin extends RoleName("Admin")
  case Curator extends RoleName("Curator")
  case Default extends RoleName("Default")
  case Mentor extends RoleName("Mentor")
  case Moderator extends RoleName("Moderator")
  case Roop extends RoleName("Roop")
  case Student extends RoleName("Student")
  case Teacher extends RoleName("Teacher")

object RoleName:
  def fromString(name: String): Option[RoleName] =
    RoleName.values.find(_.name.toLowerCase == name.toLowerCase)
