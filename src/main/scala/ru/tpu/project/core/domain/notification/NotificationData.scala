package ru.tpu.project.core.domain.notification

import io.circe.Decoder
import io.circe.Encoder
import io.circe.Json
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import io.circe.syntax.*
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationId
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationStatus
import sttp.tapir.Schema

sealed trait NotificationData

final case class InvitationReceivedData(
  applicationId: ProjectRoleApplicationId,
  projectId: ProjectId,
  projectTitle: SafeString[35, 100]
) extends NotificationData

final case class ApplicationReceivedData(
  applicationId: ProjectRoleApplicationId,
  projectId: ProjectId,
  projectTitle: SafeString[35, 100],
) extends NotificationData

final case class ApplicationStatusChangedData(
  applicationId: ProjectRoleApplicationId,
  projectId: ProjectId,
  projectTitle: SafeString[35, 100],
  status: ProjectRoleApplicationStatus
) extends NotificationData

final case class InvitationStatusChangedData(
  applicationId: ProjectRoleApplicationId,
  projectId: ProjectId,
  projectTitle: SafeString[35, 100],
  status: ProjectRoleApplicationStatus
) extends NotificationData

final case class ProjectCreatedData(
  projectId: ProjectId,
  projectTitle: SafeString[35, 100]
) extends NotificationData

final case class ProjectStatusChangedData(
  projectId: ProjectId,
  projectTitle: SafeString[35, 100],
  status: ProjectStatus
) extends NotificationData

final case class InfoData(
  message: SafeString[1, 512]
) extends NotificationData

object NotificationData:
  given Encoder[NotificationData] = Encoder.instance:
    case d: InvitationReceivedData => d.asJson
    case d: ApplicationReceivedData => d.asJson
    case d: ApplicationStatusChangedData => d.asJson
    case d: InvitationStatusChangedData => d.asJson
    case d: ProjectCreatedData => d.asJson
    case d: ProjectStatusChangedData => d.asJson
    case d: InfoData => d.asJson

  def decodeData[T <: NotificationData](
    notificationType: NotificationType[T],
    json: Json
  ): Either[io.circe.Error, T] =
    notificationType match
      case NotificationType.InvitationReceived => json.as[InvitationReceivedData]
      case NotificationType.ApplicationRecived => json.as[ApplicationReceivedData]
      case NotificationType.ApplicationStatusChanged => json.as[ApplicationStatusChangedData]
      case NotificationType.InvitationStatusChanged => json.as[InvitationStatusChangedData]
      case NotificationType.ProjectCreated => json.as[ProjectCreatedData]
      case NotificationType.ProjectStatusChanged => json.as[ProjectStatusChangedData]
      case NotificationType.Info => json.as[InfoData]

  given Encoder[InvitationReceivedData] = deriveEncoder
  given Decoder[InvitationReceivedData] = deriveDecoder

  given Encoder[ApplicationReceivedData] = deriveEncoder
  given Decoder[ApplicationReceivedData] = deriveDecoder

  given Encoder[ApplicationStatusChangedData] = deriveEncoder
  given Decoder[ApplicationStatusChangedData] = deriveDecoder

  given Encoder[InvitationStatusChangedData] = deriveEncoder
  given Decoder[InvitationStatusChangedData] = deriveDecoder

  given Encoder[ProjectCreatedData] = deriveEncoder
  given Decoder[ProjectCreatedData] = deriveDecoder

  given Encoder[ProjectStatusChangedData] = deriveEncoder
  given Decoder[ProjectStatusChangedData] = deriveDecoder

  given Encoder[InfoData] = deriveEncoder
  given Decoder[InfoData] = deriveDecoder

  given Schema[InvitationReceivedData] = Schema.derived
  given Schema[ApplicationReceivedData] = Schema.derived
  given Schema[ApplicationStatusChangedData] = Schema.derived
  given Schema[InvitationStatusChangedData] = Schema.derived
  given Schema[ProjectCreatedData] = Schema.derived
  given Schema[ProjectStatusChangedData] = Schema.derived
  given Schema[InfoData] = Schema.derived
