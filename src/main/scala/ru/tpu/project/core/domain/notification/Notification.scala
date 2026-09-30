package ru.tpu.project.core.domain.notification

import ru.tpu.project.core.domain.user.UserId

import java.time.Instant

case class Notification[T <: NotificationData](
  notificationId: NotificationId,
  recipientId: UserId,
  notificationType: NotificationType[T],
  createdAt: Instant,
  viewedAt: Option[Instant],
  deletedAt: Option[Instant],
  isQuiet: Boolean,
  data: T
)
