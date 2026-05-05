package ru.tpu.project.core.domain.project

case class ProjectCheckpoint(value: String) //TODO

object ProjectCheckpoint:

  def unsafe(s: String): ProjectCheckpoint = {
    ProjectCheckpoint(s)
  }
