package ru.tpu.project

import cats.effect.{IO, IOApp}
import cats.effect.ExitCode

object Main extends IOApp:
  def run(args: List[String]): IO[ExitCode] =
    args match {
      case List() => app.prod.ShowcasebackendServer.run[IO].as(ExitCode.Success)
      case _      => IO.pure(ExitCode.Error)
    }
