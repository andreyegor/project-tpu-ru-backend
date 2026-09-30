package ru.tpu.project.core.algebra.repository.notification

import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.notification.CreateNotification
import ru.tpu.project.core.domain.notification.Notification
import ru.tpu.project.core.domain.notification.NotificationData
import ru.tpu.project.core.domain.notification.NotificationId
import ru.tpu.project.core.domain.user.UserId

trait NotificationRepository[F[_]]:
  def create[T <: NotificationData](
    n: CreateNotification[T]
  ): EitherT[F, RepositoryError, Unit]

  def findNewest(
    recipientId: UserId,
    offset: Int,
    limit: Int
  ): EitherT[F, RepositoryError, (hits: List[Notification[?]], total: Long)]

  def view(
    notificationIds: Set[NotificationId]
  ): EitherT[F, RepositoryError, Unit]

  def delete(
    notificationId: NotificationId
  ): EitherT[F, RepositoryError, Boolean]
