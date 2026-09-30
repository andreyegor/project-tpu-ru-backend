package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.data.NonEmptyList
import cats.effect.Async
import cats.syntax.all.*
import doobie.*
import doobie.implicits.*
import doobie.postgres.circe.jsonb.implicits.*
import doobie.postgres.implicits.*
import io.circe.Json
import io.circe.syntax.*
import ru.tpu.project.core.algebra.repository.notification.NotificationRepository
import ru.tpu.project.core.domain.common.strings.LimitedString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.notification.*
import ru.tpu.project.core.domain.user.UserId

import java.time.Instant

private type Row = (
  String,
  Int,
  Instant,
  Option[Instant],
  Option[Instant],
  Boolean,
  String,
  Json
)

object NotificationDoobie:

  private def toNotification(row: Row): Either[RepositoryError, Notification[?]] =
    val (
      notificationId,
      recipientId,
      createdAt,
      viewedAt,
      deletedAt,
      isQuiet,
      notificationType,
      data
    ) = row
    for
      notificationType <- NotificationType
        .fromId(LimitedString.trust[1, 63](notificationType))
        .toRight(
          RepositoryError.NotFound(
            "NOTIFICATION_TYPE_NOT_FOUND",
            s"Unknown notification type id: $notificationType"
          )
        )
      data <- NotificationData
        .decodeData(notificationType, data).left.map: err =>
          RepositoryError.NotFound(
            "NOTIFICATION_DATA_CORRUPTED",
            s"Failed to decode notification data for type $notificationType: $err"
          )
    yield
      Notification(
        NotificationId.unsafe(notificationId),
        UserId(recipientId),
        notificationType,
        createdAt,
        viewedAt,
        deletedAt,
        isQuiet,
        data
      )

  def impl[F[_]: Async](xa: Transactor[F]): NotificationRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new NotificationRepository[F]:

      override def create[T <: NotificationData](
        n: CreateNotification[T]
      ): EitherT[F, RepositoryError, Unit] =
        runDoobie(
          sql"""
            INSERT INTO notifications (notification_id, notification_type, recipient_id, created_at, viewed_at, deleted_at, is_quiet, data)
            VALUES (
              ${NotificationId.random.value},
              ${n.notificationType.id.value},
              ${n.recipientId.value},
              ${Instant.now()},
              NULL,
              NULL,
              ${n.isQuiet},
              ${(n.data: NotificationData).asJson}
            )
          """.update.run.void
        )

      override def findNewest(
        recipientId: UserId,
        offset: Int,
        limit: Int
      ): EitherT[F, RepositoryError, (hits: List[Notification[?]], total: Long)] =
        val query: ConnectionIO[(List[Row], Long)] =
          for
            total <- sql"""
              SELECT COUNT(*)
              FROM notifications
              WHERE recipient_id = ${recipientId.value} AND deleted_at IS NULL
            """.query[Long].unique
            rows <-
              sql"""
                SELECT notification_id, recipient_id, created_at, viewed_at, deleted_at, is_quiet, notification_type, data
                FROM notifications
                WHERE recipient_id = ${recipientId.value} AND deleted_at IS NULL
                ORDER BY created_at DESC, notification_id DESC
                LIMIT $limit OFFSET $offset
              """.query[Row].to[List]
          yield (rows, total)

        runDoobie(query).flatMap { case (rows, total) =>
          EitherT
            .fromEither[F](rows.traverse(toNotification))
            .map(hits => (hits = hits, total = total))
        }

      override def view(
        notificationIds: Set[NotificationId]
      ): EitherT[F, RepositoryError, Unit] =
        if notificationIds.isEmpty then EitherT.pure(())
        else
          val ids = NonEmptyList.fromListUnsafe(notificationIds.toList.map(_.value))
          val now = Instant.now()
          runDoobie(
            (fr"""
              UPDATE notifications
              SET viewed_at = $now
              WHERE viewed_at IS NULL
                AND deleted_at IS NULL
                AND
            """ ++ Fragments.in(fr"notification_id", ids)).update.run.void
          )

      override def delete(
        notificationId: NotificationId
      ): EitherT[F, RepositoryError, Boolean] =
        runDoobie(
          sql"""
            UPDATE notifications
            SET deleted_at = ${Instant.now()}
            WHERE notification_id = ${notificationId.value}
              AND deleted_at IS NULL
          """.update.run.map(_ == 1)
        )
