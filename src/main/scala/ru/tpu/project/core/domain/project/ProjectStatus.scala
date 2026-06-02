package ru.tpu.project.core.domain.project

import io.circe.Decoder
import io.circe.Encoder

import scala.util.Try
import sttp.tapir.Schema

enum ProjectStatus:
  case Pending
  case Active
  case Completed
  case Archived
  case Rejected

object ProjectStatus:

  def fromString(s: String): Option[ProjectStatus] =
    s.toLowerCase match {
      case "approved"  => Some(ProjectStatus.Active)
      case "rejected"  => Some(ProjectStatus.Rejected)
      case "pending"   => Some(ProjectStatus.Pending)
      case "completed" => Some(ProjectStatus.Completed)
      case "active"    => Some(ProjectStatus.Active)
      case "archived"  => Some(ProjectStatus.Archived)
      case _           => None
    }

  given Encoder[ProjectStatus] = Encoder.encodeString.contramap(_.toString)

  given Decoder[ProjectStatus] = Decoder.decodeString.emap { str =>
    fromString(str).toRight(s"Invalid ProjectStatus: $str")
  }

  given Schema[ProjectStatus] = Schema.derivedEnumeration()
