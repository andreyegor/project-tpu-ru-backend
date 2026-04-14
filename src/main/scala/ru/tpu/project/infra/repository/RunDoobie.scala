package ru.tpu.project.infra.repository

import cats.MonadThrow
import cats.data.EitherT
import cats.effect.kernel.Async
import cats.syntax.all._
import doobie._
import doobie.implicits._

import ru.tpu.project.core.domain.error.RepositoryError

private[repository] trait RunTransaction[F[_], DTO[_]]:
  def apply[T](tx: DTO[T]): EitherT[F, RepositoryError, T]

private[repository] object RunDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): RunTransaction[F, ConnectionIO] =
    new RunTransaction[F, ConnectionIO] {
      override def apply[A](
        tx: ConnectionIO[A]
      ): EitherT[F, RepositoryError, A] = {
        val M = MonadThrow[ConnectionIO]
        val handeled =
          tx.attempt
            .flatMap {
              case Right(value) => M.pure(Right(value))
              case Left(e: java.sql.SQLException) =>
                e.getSQLState match {
                  case "23505" =>
                    M.pure(
                      Left(RepositoryError.Conflict("CONFLICT", "Entity already exists or unique constraint violated"): RepositoryError)
                    )
                  case "23503" =>
                    M.pure(
                      Left(RepositoryError.NotFound("NOT_FOUND", "Referenced entity does not exist"): RepositoryError)
                    )
                  case "23502" => // полукостыль для KeyWord, TODO - описать в логике
                    M.pure(
                      Left(RepositoryError.NotFound("NOT_FOUND", "Required database field is missing (NOT NULL constraint violated)"): RepositoryError)
                    )
                  case _ => M.raiseError(e)
                }

              case Left(other) =>
                M.raiseError(other)
            }
            .transact(xa)
        EitherT(handeled)
      }
    }
