package ru.tpu.project.http.routes.auth


object AuthOpenApiSchemas:
  val successWithCookies =
    sttp.tapir.headers.description("Установлены куки для аутентификации")

  case class CodeReq(code: String, codeVerifier: String)
