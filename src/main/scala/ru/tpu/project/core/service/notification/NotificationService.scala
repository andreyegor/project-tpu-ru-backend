package ru.tpu.project.core.service.notification

import cats.MonadThrow
import cats.data.EitherT
import cats.syntax.all.*
import ru.tpu.project.core.algebra.repository.notification.NotificationRepository
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.notification.CreateNotification
import ru.tpu.project.core.domain.notification.InfoData
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.notification.NotificationId
import ru.tpu.project.core.domain.notification.NotificationType
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.common.CheckCapabilities

trait NotificationService[F[_]]:
  def findNewest(
    callerId: UserId,
    offset: Int,
    limit: Int
  ): EitherT[F, AppError, NotificationFindResponse]

  def delete(
    callerId: UserId,
    notificationId: NotificationId
  ): EitherT[F, AppError, Unit]

  def view(
    callerId: UserId,
    notifications: Set[NotificationId]
  ): EitherT[F, AppError, Unit]

  def create(
    callerId: UserId,
    request: NotificationCreateRequest
  ): EitherT[F, AppError, Unit]

object NotificationService:
  def impl[F[_]: MonadThrow](
    notificationRepository: NotificationRepository[F],
    checkCapabilities: CheckCapabilities[F]
  ): NotificationService[F] =
    new NotificationService[F]:
      override def findNewest(
        callerId: UserId,
        offset: Int,
        limit: Int
      ): EitherT[F, AppError, NotificationFindResponse] =
        notificationRepository
          .findNewest(callerId, offset, limit)
          .leftMap(identity)
          .map: result =>
            NotificationFindResponse(
              result.hits.map(NotificationResponse.from),
              result.total,
              offset,
              limit
            )

      override def delete(
        callerId: UserId,
        notificationId: NotificationId
      ): EitherT[F, AppError, Unit] =
        notificationRepository
          .delete(notificationId)
          .leftMap(identity)
          .flatMap:
            if _ then EitherT.pure(())
            else
              EitherT.leftT(
                RepositoryError.NotFound("NOTIFICATION_NOT_FOUND", "Notification not found"): AppError
              )

      override def view(
        callerId: UserId,
        notifications: Set[NotificationId]
      ): EitherT[F, AppError, Unit] =
        notificationRepository.view(notifications).leftMap(identity)

      override def create(
        callerId: UserId,
        request: NotificationCreateRequest
      ): EitherT[F, AppError, Unit] =
        for
          _ <- checkCapabilities.subsetOrError(callerId, Set(UserCapability.CanSendInfoNotifications))
          message <- EitherT.fromEither[F](SafeString.from[1, 512](request.message)).leftWiden[AppError]
          _ <- request.recipientIds.toList.traverse_ { recipientId =>
            notificationRepository.create(
              CreateNotification(
                recipientId = recipientId,
                notificationType = NotificationType.Info,
                data = InfoData(message),
                isQuiet = request.isQuiet
              )
            ).leftMap(identity)
          }
        yield ()
