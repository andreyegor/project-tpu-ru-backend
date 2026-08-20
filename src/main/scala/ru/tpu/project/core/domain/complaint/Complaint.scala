package ru.tpu.project.core.domain.complaint

import java.time.Instant
import io.circe.Decoder
import io.circe.Encoder
import sttp.tapir.Codec
import sttp.tapir.CodecFormat
import sttp.tapir.DecodeResult
import sttp.tapir.Schema
import ru.tpu.project.core.domain.user.UserId

final case class ComplaintId(value: Int) extends AnyVal

object ComplaintId:
  given Encoder[ComplaintId] = Encoder.encodeInt.contramap(_.value)
  given Decoder[ComplaintId] = Decoder.decodeInt.map(ComplaintId(_))
  given Schema[ComplaintId] = Schema.schemaForInt.map(i => Some(ComplaintId(i)))(_.value)
  given Codec[String, ComplaintId, CodecFormat.TextPlain] =
    Codec.int.map(ComplaintId(_))(_.value)

enum ComplaintStatus(val str: String):
  case Pending extends ComplaintStatus("Pending")
  case Resolved extends ComplaintStatus("Resolved")
  case Dismissed extends ComplaintStatus("Dismissed")

object ComplaintStatus:
  def fromString(s: String): Option[ComplaintStatus] =
    ComplaintStatus.values.find(_.str.equalsIgnoreCase(s))

  given Encoder[ComplaintStatus] = Encoder.encodeString.contramap(_.str)
  given Decoder[ComplaintStatus] = Decoder.decodeString.emap { str =>
    fromString(str).toRight(s"Invalid ComplaintStatus: $str")
  }
  given Schema[ComplaintStatus] = Schema.derivedEnumeration()

case class Complaint(
  id: ComplaintId,
  reporterId: UserId,
  targetUserId: UserId,
  reason: String,
  status: ComplaintStatus,
  createdAt: Instant,
  resolvedAt: Option[Instant],
  resolvedBy: Option[UserId]
)
