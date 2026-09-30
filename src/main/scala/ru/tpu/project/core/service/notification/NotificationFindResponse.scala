package ru.tpu.project.core.service.notification

import io.circe.Decoder
import io.circe.Encoder
import io.circe.Json
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import io.circe.syntax.*
import ru.tpu.project.core.domain.notification.*
import ru.tpu.project.core.domain.user.UserId
import sttp.tapir.Schema
import sttp.tapir.SchemaType
import sttp.tapir.Validator
import sttp.tapir.json.circe.*

import java.time.Instant

case class NotificationResponse(
  notificationId: NotificationId,
  recipientId: UserId,
  notificationType: String,
  createdAt: Instant,
  viewedAt: Option[Instant],
  deletedAt: Option[Instant],
  isQuiet: Boolean,
  data: Json
)

object NotificationResponse:
  given Encoder[NotificationResponse] = deriveEncoder
  given Decoder[NotificationResponse] = deriveDecoder
  
  private val dataSchema: Schema[Json] =
    Schema(
      SchemaType.SCoproduct[Json](
        List(
          summon[Schema[InvitationReceivedData]],
          summon[Schema[ApplicationReceivedData]],
          summon[Schema[ApplicationStatusChangedData]],
          summon[Schema[InvitationStatusChangedData]],
          summon[Schema[ProjectCreatedData]],
          summon[Schema[ProjectStatusChangedData]],
          summon[Schema[InfoData]]
        ),
        None
      )(_ => None),
      Some(Schema.SName("NotificationData"))
    ).description("Структура зависит от notificationType")

  given Schema[NotificationResponse] =
    Schema
      .derived[NotificationResponse]
      .modify(_.notificationType)(_.validate(Validator.enumeration(NotificationType.values.map(_.id.value).toList)))
      .modify(_.data)(_ => dataSchema)

  def from(n: Notification[?]): NotificationResponse =
    NotificationResponse(
      notificationId = n.notificationId,
      recipientId = n.recipientId,
      notificationType = n.notificationType.id.value,
      createdAt = n.createdAt,
      viewedAt = n.viewedAt,
      deletedAt = n.deletedAt,
      isQuiet = n.isQuiet,
      data = (n.data: NotificationData).asJson
    )

case class NotificationFindResponse(
  hits: List[NotificationResponse],
  total: Long,
  offset: Int,
  limit: Int
)

object NotificationFindResponse:
  given Encoder[NotificationFindResponse] = deriveEncoder
  given Decoder[NotificationFindResponse] = deriveDecoder
  given Schema[NotificationFindResponse] = Schema.derived