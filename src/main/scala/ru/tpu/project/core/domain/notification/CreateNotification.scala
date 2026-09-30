package ru.tpu.project.core.domain.notification

import ru.tpu.project.core.domain.user.UserId

case class CreateNotification[T <: NotificationData](
  recipientId: UserId,
  notificationType: NotificationType[T],
  data: T,
  isQuiet: Boolean = true
)
