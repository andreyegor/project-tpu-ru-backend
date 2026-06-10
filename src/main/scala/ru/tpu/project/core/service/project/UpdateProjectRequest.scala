package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.derivation.Configuration
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import io.scalaland.chimney.Transformer
import io.scalaland.chimney.dsl.into
import io.scalaland.chimney.dsl.transformInto
import sttp.tapir.Schema

import ru.tpu.project.core.domain.common.lists.LimitedList
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.project.role.ProjectRoleId
import ru.tpu.project.core.domain.project.role.ProjectRoleTypeId
import ru.tpu.project.core.domain.project.tag.ProjectTagId
import ru.tpu.project.core.domain.project.usecase.dto.DtoAudienceSegmentUpdate
import ru.tpu.project.core.domain.project.usecase.dto.DtoProjectDetailsUpdate

sealed trait UpdateProjectRequest:
  def title: SafeString[100, 500]
  def description: SafeString[100, 500]
  def roles: List[RoleUpdateDto]
  def tagIds: Set[ProjectTagId]

  def toDetailsUpdate: DtoProjectDetailsUpdate

object UpdateProjectRequest:
  given given_Configuration: Configuration = Configuration.default.withDiscriminator("type")

  case class Study(
    title: SafeString[100, 500],
    description: SafeString[100, 500],
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    prdMeta: UpdateStudyPrdMeta
  ) extends UpdateProjectRequest:

    override def toDetailsUpdate: DtoProjectDetailsUpdate =
      this.into[DtoProjectDetailsUpdate.Study].transform

  case class Case(
    title: SafeString[100, 500],
    description: SafeString[100, 500],
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    prdMeta: UpdateCasePrdMeta
  ) extends UpdateProjectRequest:

    override def toDetailsUpdate: DtoProjectDetailsUpdate =
      this.into[DtoProjectDetailsUpdate.Case].transform

  case class Real(
    title: SafeString[100, 500],
    description: SafeString[100, 500],
    roles: List[RoleUpdateDto],
    tagIds: Set[ProjectTagId],
    prdMeta: UpdateRealPrdMeta
  ) extends UpdateProjectRequest:

    override def toDetailsUpdate: DtoProjectDetailsUpdate =
      this.into[DtoProjectDetailsUpdate.Real].transform

  import io.circe.derivation.{ConfiguredDecoder, ConfiguredEncoder}

  given Decoder[UpdateProjectRequest] = ConfiguredDecoder.derived[UpdateProjectRequest]

  given Encoder[UpdateProjectRequest] = ConfiguredEncoder.derived[UpdateProjectRequest]

  given Schema[UpdateProjectRequest] = Schema.derived[UpdateProjectRequest]

case class AudienceSegmentUpdate(
  title: SafeString[1, 70],
  minAge: Option[Int],
  maxAge: Option[Int],
  description: SafeString[100, 200]
)

object AudienceSegmentUpdate:
  given Decoder[AudienceSegmentUpdate] = deriveDecoder
  given Encoder[AudienceSegmentUpdate] = deriveEncoder
  given Schema[AudienceSegmentUpdate] = Schema.derived

  given audienceLimitedListTransformer: Transformer[
    LimitedList[1, 3, AudienceSegmentUpdate],
    LimitedList[1, 3, DtoAudienceSegmentUpdate]
  ] with
    def transform(
      src: LimitedList[1, 3, AudienceSegmentUpdate]
    ): LimitedList[1, 3, DtoAudienceSegmentUpdate] =
      LimitedList.trust(src.value.map(_.transformInto[DtoAudienceSegmentUpdate]))

case class RoleUpdateDto(
  roleId: Option[ProjectRoleId],
  roleTypeId: ProjectRoleTypeId,
  placesCount: Int,
  minPlacesCount: Int,
  metaDescription: SafeString[4, 512]
)

object RoleUpdateDto:
  given Decoder[RoleUpdateDto] = deriveDecoder[RoleUpdateDto]
  given Encoder[RoleUpdateDto] = deriveEncoder[RoleUpdateDto]
  given Schema[RoleUpdateDto] = Schema.derived[RoleUpdateDto]

case class UpdateStudyPrdMeta(
  prerequisites: SafeString[200, 600],
  projectGoal: SafeString[100, 500],
  keyFunctionality: LimitedList[0, 6, SafeString[30, 300]]
)

object UpdateStudyPrdMeta:
  given Decoder[UpdateStudyPrdMeta] = deriveDecoder
  given Encoder[UpdateStudyPrdMeta] = deriveEncoder
  given Schema[UpdateStudyPrdMeta] = Schema.derived

case class UpdateCasePrdMeta(
  prerequisites: SafeString[200, 600],
  audience: LimitedList[1, 3, AudienceSegmentUpdate],
  projectGoal: SafeString[100, 500],
  functional: List[SafeString[50, 600]],
  problemStatement: SafeString[100, 1500]
)

object UpdateCasePrdMeta:
  given Decoder[UpdateCasePrdMeta] = deriveDecoder
  given Encoder[UpdateCasePrdMeta] = deriveEncoder
  given Schema[UpdateCasePrdMeta] = Schema.derived

case class UpdateRealPrdMeta(
  productVision: SafeString[100, 500],
  audience: LimitedList[1, 3, DtoAudienceSegmentUpdate],
  projectGoal: SafeString[100, 500],
  businessGoal: SafeString[100, 500],
  functional: List[SafeString[100, 500]],
  nonFunctional: List[SafeString[100, 500]],
  businessMetrics: List[SafeString[100, 500]],
  projectPlan: List[SafeString[100, 500]]
)

object UpdateRealPrdMeta:
  given Decoder[UpdateRealPrdMeta] = deriveDecoder
  given Encoder[UpdateRealPrdMeta] = deriveEncoder
  given Schema[UpdateRealPrdMeta] = Schema.derived
