package ru.tpu.project.core.service.notification

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import ru.tpu.project.core.domain.user.UserId
import sttp.tapir.Schema

case class NotificationCreateRequest(
  recipientIds: Set[UserId],
  message: String,
  isQuiet: Boolean = true
)

object NotificationCreateRequest:
  given Decoder[NotificationCreateRequest] = deriveDecoder
  given Encoder[NotificationCreateRequest] = deriveEncoder
  given Schema[NotificationCreateRequest] = Schema.derived
