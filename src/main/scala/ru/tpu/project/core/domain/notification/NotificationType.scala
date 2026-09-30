package ru.tpu.project.core.domain.notification

import ru.tpu.project.core.domain.common.strings.LimitedString

enum NotificationType[T <: NotificationData](val id: LimitedString[1, 63]):
  // При добавлении нового NotificationType нужно добавить его Data-схему
  // src/main/scala/ru/tpu/project/core/domain/notification/NotificationData.scala
  // И в этот список для корректной генерации опенапи
  // src/main/scala/ru/tpu/project/core/service/notification/NotificationFindResponse.scala
  case InvitationReceived
  extends NotificationType[InvitationReceivedData](
    LimitedString.trust("INVITATION_RECEIVED")
  )

  case ApplicationRecived
  extends NotificationType[ApplicationReceivedData](
    LimitedString.trust("APPLICATION_RECEIVED")
  )

  case ApplicationStatusChanged
  extends NotificationType[ApplicationStatusChangedData](
    LimitedString.trust("APPLICATION_STATUS_CHANGED")
  )

  case InvitationStatusChanged
  extends NotificationType[InvitationStatusChangedData](
    LimitedString.trust("INVITATION_STATUS_CHANGED")
  )

  case ProjectCreated
  extends NotificationType[ProjectCreatedData](
    LimitedString.trust("PROJECT_CREATED")
  )

  case ProjectStatusChanged
  extends NotificationType[ProjectStatusChangedData](
    LimitedString.trust("PROJECT_STATUS_CHANGED")
  )

  case Info
  extends NotificationType[InfoData](
    LimitedString.trust("INFO")
  )

object NotificationType:
  def fromId(
    id: LimitedString[1, 63]
  ): Option[NotificationType[?]] =
    NotificationType.values.find(_.id == id)
