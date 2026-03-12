package ru.tpu.project.core.domain.project.role

import doobie.postgres.implicits._
import doobie.util.Get
import doobie.util.Put
import doobie.util.meta.Meta
import io.circe.Decoder
import io.circe.Encoder
import io.circe.KeyDecoder
import io.circe.KeyEncoder

import java.util.UUID

opaque type ProjectRoleId = UUID

object ProjectRoleId:
  def apply(u: UUID): ProjectRoleId = u

  def random: ProjectRoleId = UUID.randomUUID()
  extension (u: ProjectRoleId) def value: UUID = u

  given Get[ProjectRoleId] =
    Get[UUID].map(ProjectRoleId(_))
  given Put[ProjectRoleId] =
    Put[UUID].contramap(_.value)

  given Meta[ProjectRoleId] =
    Meta[UUID].timap(ProjectRoleId(_))(_.value)
  given Meta[Array[ProjectRoleId]] =
    Meta[Array[UUID]]
      .timap(_.map(ProjectRoleId(_)))(_.map(_.value))

  given Decoder[ProjectRoleId] =
    Decoder.decodeString.map(s => ProjectRoleId(UUID.fromString(s)))
  given Encoder[ProjectRoleId] =
    Encoder.encodeString.contramap(_.value.toString)

  given KeyEncoder[ProjectRoleId] = KeyEncoder.instance(_.value.toString)
  given KeyDecoder[ProjectRoleId] =
    KeyDecoder.instance(s => scala.util.Try(UUID.fromString(s)).toOption)
