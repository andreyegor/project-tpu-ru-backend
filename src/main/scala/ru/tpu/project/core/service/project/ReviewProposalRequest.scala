package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.proposal.ProposalStatus

case class ReviewProposalRequest(
  verdict: ProposalStatus,
  comment: Option[String] = None
)

object ReviewProposalRequest:
  given Decoder[ReviewProposalRequest] = deriveDecoder
  given Encoder[ReviewProposalRequest] = deriveEncoder
  given Schema[ReviewProposalRequest] = Schema.derived
