package ru.tpu.project.core.domain.project

import java.util.UUID

case class ProjectId(
    value: UUID,
    verbose: Option[
      String
    ] // такой id имеют все текущие проекты, проирзводная из его названия. Завершённый проект освобождает красивый id
)
