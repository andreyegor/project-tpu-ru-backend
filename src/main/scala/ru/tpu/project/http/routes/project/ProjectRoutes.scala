package ru.tpu.project.http.routes.project

import cats.effect.Async
import cats.syntax.all.*
import org.http4s.HttpRoutes
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.project.CreateProjectRequest
import ru.tpu.project.core.service.project.ProjectResponse
import ru.tpu.project.core.service.project.ProjectService
import ru.tpu.project.http.common.TapirCommon.appErrorToTapir
import ru.tpu.project.http.common.TapirCommon.serverInterpreter
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.project.ProjectErrors.createProjectErrorOutput
import ru.tpu.project.http.routes.project.ProjectErrors.getProjectErrorOutput

object ProjectRoutes:
  private val accessCookieInput = cookie[Option[SessionAccessToken]]("accessToken")

  // GET /api/projects/{projectId}
  private val getProjectEndpoint = endpoint.get
    .in("projects" / path[String]("projectId"))
    .out(jsonBody[ProjectResponse])
    .errorOut(getProjectErrorOutput)

  // POST /api/projects
  private val createProjectEndpoint = endpoint.post
    .in("projects")
    .in(jsonBody[CreateProjectRequest].description("Данные для создания проекта"))
    .out(jsonBody[ProjectResponse].description("Созданный проект"))
    .errorOut(createProjectErrorOutput)

  def publicEndpoints: List[AnyEndpoint] =
    List(getProjectEndpoint).map(_.tag("project"))

  def authedEndpoints: List[AnyEndpoint] =
    List(createProjectEndpoint).map(_.tag("project"))

  def routes[F[_]: Async](
    projectService: ProjectService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val getProjectsServer = getProjectEndpoint.serverLogic { projectIdStr =>
      val projectId = ProjectId.unsafe(projectIdStr)
      projectService
        .getProject(projectId)
        .value
        .map(_.leftMap(appErrorToTapir))
    }

    val postProjectServer = createProjectEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (adminId: UserId) => payload =>
        projectService
          .createProject(adminId, payload)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(List(getProjectsServer, postProjectServer))
