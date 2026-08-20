package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all.*
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*
import java.time.Instant

import ru.tpu.project.core.algebra.repository.complaint.ComplaintRepository
import ru.tpu.project.core.domain.complaint.*
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.user.UserId

object ComplaintDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): ComplaintRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)
    new ComplaintRepository[F]:
      override def create(reporterId: UserId, targetUserId: UserId, reason: String, now: Instant): EitherT[F, RepositoryError, ComplaintId] =
        val query = sql"""
          INSERT INTO user_complaints (reporter_id, target_user_id, reason, status, created_at)
          VALUES (${reporterId.value}, ${targetUserId.value}, $reason, ${ComplaintStatus.Pending.str}, $now)
          RETURNING complaint_id
        """.query[Int].unique.map(ComplaintId(_))
        runDoobie(query)

      override def find(id: ComplaintId): EitherT[F, RepositoryError, Option[Complaint]] =
        val query = sql"""
          SELECT complaint_id, reporter_id, target_user_id, reason, status, created_at, resolved_at, resolved_by
          FROM user_complaints
          WHERE complaint_id = ${id.value}
        """.query[(Int, Int, Int, String, String, Instant, Option[Instant], Option[Int])].option.map {
          _.map { case (cId, rId, tId, reason, statusStr, createdAt, resAt, resBy) =>
            Complaint(
              id = ComplaintId(cId),
              reporterId = UserId(rId),
              targetUserId = UserId(tId),
              reason = reason,
              status = ComplaintStatus.fromString(statusStr).getOrElse(ComplaintStatus.Pending),
              createdAt = createdAt,
              resolvedAt = resAt,
              resolvedBy = resBy.map(UserId(_))
            )
          }
        }
        runDoobie(query)

      override def findPending(offset: Int, limit: Int): EitherT[F, RepositoryError, (List[Complaint], Long)] =
        val transaction: ConnectionIO[(List[Complaint], Long)] = for {
          total <- sql"SELECT COUNT(*) FROM user_complaints WHERE status = ${ComplaintStatus.Pending.str}"
            .query[Long].unique
          rows <- sql"""
            SELECT complaint_id, reporter_id, target_user_id, reason, status, created_at, resolved_at, resolved_by
            FROM user_complaints
            WHERE status = ${ComplaintStatus.Pending.str}
            ORDER BY created_at ASC
            LIMIT $limit OFFSET $offset
          """.query[(Int, Int, Int, String, String, Instant, Option[Instant], Option[Int])].to[List]
        } yield
          val complaints = rows.map { case (cId, rId, tId, reason, statusStr, createdAt, resAt, resBy) =>
            Complaint(
              id = ComplaintId(cId),
              reporterId = UserId(rId),
              targetUserId = UserId(tId),
              reason = reason,
              status = ComplaintStatus.fromString(statusStr).getOrElse(ComplaintStatus.Pending),
              createdAt = createdAt,
              resolvedAt = resAt,
              resolvedBy = resBy.map(UserId(_))
            )
          }
          (complaints, total)

        runDoobie(transaction)

      override def updateStatus(id: ComplaintId, status: ComplaintStatus, resolvedBy: UserId, resolvedAt: Instant): EitherT[F, RepositoryError, Unit] =
        val query = sql"""
          UPDATE user_complaints
          SET status = ${status.str}, resolved_by = ${resolvedBy.value}, resolved_at = $resolvedAt
          WHERE complaint_id = ${id.value}
        """.update.run.void
        runDoobie(query)
