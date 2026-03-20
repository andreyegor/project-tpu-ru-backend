package ru.tpu.project.core.domain.project.role.application

import doobie.postgres.implicits._
import doobie.util.Get
import doobie.util.Put
import io.circe.Decoder
import io.circe.Encoder
import org.http4s.ParseFailure
import org.http4s.QueryParamDecoder

import java.util.UUID

opaque type ProjectRoleApplicationId = UUID

object ProjectRoleApplicationId:
  def apply(u: UUID): ProjectRoleApplicationId = u
  def random: ProjectRoleApplicationId = UUID.randomUUID()
  extension (u: ProjectRoleApplicationId) def value: UUID = u

  given Decoder[ProjectRoleApplicationId] =
    Decoder.decodeString.map(s => ProjectRoleApplicationId(UUID.fromString(s)))
  given Encoder[ProjectRoleApplicationId] =
    Encoder.encodeString.contramap(_.value.toString)

  given Get[ProjectRoleApplicationId] =
    Get[UUID].map(ProjectRoleApplicationId(_))
  given Put[ProjectRoleApplicationId] =
    Put[UUID].contramap(_.value)

  given QueryParamDecoder[ProjectRoleApplicationId] =
    QueryParamDecoder[String].emap { str =>
      try Right(ProjectRoleApplicationId(UUID.fromString(str)))
      catch {
        case _: IllegalArgumentException =>
          Left(
            ParseFailure(
              "Invalid ProjectRoleApplicationId",
              s"'$str' is not a valid UUID"
            )
          )
      }
    }
