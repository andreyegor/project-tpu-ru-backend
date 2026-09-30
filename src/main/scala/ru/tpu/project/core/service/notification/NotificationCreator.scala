package ru.tpu.project.core.service.notification

import cats.MonadThrow
import cats.data.EitherT
import cats.syntax.all.*
import ru.tpu.project.core.algebra.repository.notification.NotificationRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.notification.CreateNotification
import ru.tpu.project.core.domain.notification.NotificationData

// Внутренний способ создания уведомлений: для сервисов бэкенда (applications, projects и т.д.).
trait NotificationCreator[F[_]]:
  def create[T <: NotificationData](
    notification: CreateNotification[T]
  ): EitherT[F, AppError, Unit]

object NotificationCreator:
  def impl[F[_]: MonadThrow](
    notificationRepository: NotificationRepository[F]
  ): NotificationCreator[F] =
    new NotificationCreator[F]:
      override def create[T <: NotificationData](
        notification: CreateNotification[T]
      ): EitherT[F, AppError, Unit] =
        notificationRepository.create(notification).leftWiden[AppError]