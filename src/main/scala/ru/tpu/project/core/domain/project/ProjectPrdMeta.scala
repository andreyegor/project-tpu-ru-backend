package ru.tpu.project.core.domain.project

import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.common.strings.SafeString

trait ProjectPrdMeta

case class StudyPrdMeta(
  problem: SafeString[1, 500],
  goal: SafeString[1, 500],
  mvp: LimitedList[1, 5, SafeString[1, 100]]
) extends ProjectPrdMeta

case class CasePrdMeta(
  problem: SafeString[1, 800],
  context: SafeString[1, 1200],
  audience: SafeString[1, 300],
  requirements: LimitedList[1, 15, SafeString[1, 150]],
  mvp: LimitedList[1, 5, SafeString[1, 100]]
) extends ProjectPrdMeta

case class RealPrdMeta(
  productVision: SafeString[1, 1100],
  projectGoal: SafeString[1, 400],
  businessGoal: SafeString[1, 400],
  metrics: LimitedList[1, 5, SafeString[1, 80]],
  audience: SafeString[1, 1500],
  requirements: LimitedList[1, 15, SafeString[1, 150]]
) extends ProjectPrdMeta
