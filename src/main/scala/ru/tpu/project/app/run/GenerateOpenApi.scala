package ru.tpu.project.app.run

import cats.effect.IO
import cats.effect.IOApp

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

import ru.tpu.project.http.openapi.OpenApiHeader
import ru.tpu.project.http.routes.auth.AuthRoutes
import ru.tpu.project.http.routes.user.UserRoutes
import sttp.apispec.openapi.Server
import sttp.apispec.openapi.circe.yaml._
import sttp.tapir.docs.openapi.OpenAPIDocsInterpreter

object GenerateOpenApi extends IOApp.Simple:
  def run: IO[Unit] =
    val allEndpoints = AuthRoutes.publicEndpoints ++ UserRoutes.publicEndpoints
    val openApi = OpenApiHeader.ServerUrls.foldLeft(
      OpenAPIDocsInterpreter()
        .toOpenAPI(allEndpoints, OpenApiHeader.Title, OpenApiHeader.Version)
    )((acc, url) => acc.addServer(Server(url)))

    val yaml = openApi.toYaml
    val outPath = Path.of("openapi.yaml")

    IO.blocking {
      Files.writeString(
        outPath,
        yaml,
        StandardCharsets.UTF_8
      )
    }.void
