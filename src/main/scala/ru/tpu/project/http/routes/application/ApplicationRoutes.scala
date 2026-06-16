package ru.tpu.project.http.routes.application

import cats.effect.Async
import cats.syntax.all.*
import org.http4s.HttpRoutes
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationId
import ru.tpu.project.core.domain.project.role.application.ProjectRoleApplicationStatus
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.application.ApplicationService
import ru.tpu.project.core.service.application.CreateApplicationRequest
import ru.tpu.project.core.service.application.CreateApplicationResponse
import ru.tpu.project.http.common.TapirCommon.serverInterpreter
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.application.ApplicationErrors.applicationErrorOutput

object ApplicationRoutes:
  private val accessCookieInput = cookie[Option[SessionAccessToken]]("accessToken")

  // POST /api/applications
  private val createApplicationEndpoint = endpoint.post
    .in("applications")
    .in(jsonBody[CreateApplicationRequest].description("Данные для подачи заявки на роль"))
    .out(jsonBody[CreateApplicationResponse].description("ID созданной заявки"))
    .errorOut(applicationErrorOutput)

  // POST /api/applications/{applicationId}/status/{Approved|Rejected}
  private val updateApplicationStatusEndpoint = endpoint.post
    .in("applications" / path[ProjectRoleApplicationId]("applicationId") / "status" / path[ProjectRoleApplicationStatus]("status"))
    .out(statusCode(sttp.model.StatusCode.NoContent).description("Статус заявки успешно обновлён"))
    .errorOut(applicationErrorOutput)

  def authedEndpoints: List[AnyEndpoint] =
    List(createApplicationEndpoint, updateApplicationStatusEndpoint).map(_.tag("application"))

  def routes[F[_]: Async](
    applicationService: ApplicationService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val createServer = createApplicationEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (studentId: UserId) => req =>
        applicationService
          .createApplication(studentId, req)
          .value
          .map(_.leftMap(_.toTapir))
      }

    val updateStatusServer = updateApplicationStatusEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (callerId: UserId) => (applicationId, status) =>
        applicationService
          .updateApplicationStatus(callerId, applicationId, status)
          .value
          .map(_.leftMap(_.toTapir))
      }

    serverInterpreter[F].toRoutes(List(createServer, updateStatusServer))
