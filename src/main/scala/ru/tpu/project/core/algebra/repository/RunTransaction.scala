package ru.tpu.project.core.algebra.repository
import cats.data.EitherT
import ru.tpu.project.core.domain.error.RepositoryError

trait RunTransaction[F[_], DTO[_]]:
  def apply[T](tx: DTO[T]): EitherT[F, RepositoryError, T]
