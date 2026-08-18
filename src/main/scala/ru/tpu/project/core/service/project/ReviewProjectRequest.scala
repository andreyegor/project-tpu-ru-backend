package ru.tpu.project.core.service.project

import io.circe.Decoder
import io.circe.Encoder
import io.circe.Json
import io.circe.syntax.*
import sttp.tapir.Schema

import ru.tpu.project.core.domain.project.ProjectStatus

case class ReviewProjectRequest(
  verdict: ProjectStatus,
  comment: Option[String]
)

object ReviewProjectRequest:
  given Decoder[ReviewProjectRequest] = Decoder.instance { c =>
    for {
      verdict <- c.downField("verdict").as[ProjectStatus]
      comment <- c.downField("comment").as[Option[String]]
    } yield ReviewProjectRequest(verdict, comment)
  }

  given Encoder[ReviewProjectRequest] = Encoder.instance { req =>
    Json.obj(
      "verdict" -> req.verdict.asJson,
      "comment" -> req.comment.asJson
    )
  }

  given Schema[ReviewProjectRequest] = Schema.derived
