package ru.tpu.project.core.algebra.repository.tag

import ru.tpu.project.core.domain.project.tag.ProjectTag

case class FindAllTagsResult (
  tags: List[ProjectTag],
  total: Long,
  offset: Int,
  limit: Int
)
