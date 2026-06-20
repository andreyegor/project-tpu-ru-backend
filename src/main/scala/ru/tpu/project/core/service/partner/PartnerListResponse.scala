package ru.tpu.project.core.service.partner

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder
import ru.tpu.project.core.domain.partner.ProjectPartner
import sttp.tapir.Schema

case class PartnerListResponse(
  partners: List[ProjectPartner],
  total: Long,
  offset: Int,
  limit: Int
)

object PartnerListResponse:
  given Encoder[PartnerListResponse] = deriveEncoder
  given Schema[PartnerListResponse] = Schema.derived[PartnerListResponse]