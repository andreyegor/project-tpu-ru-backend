package ru.tpu.project.http.routes.project

import cats.effect.Async
import cats.syntax.all.*
import org.http4s.HttpRoutes
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.project.ProjectId
import ru.tpu.project.core.domain.project.ProjectStatus
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.project.CreateProjectRequest
import ru.tpu.project.core.service.project.ProjectResponse
import ru.tpu.project.core.service.project.ProjectService
import ru.tpu.project.core.service.project.UpdateProjectRequest
import ru.tpu.project.http.common.TapirCommon.serverInterpreter
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.openapi.OpenApiCommon.appErrorToTapir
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
    .out(jsonBody[ProjectId].description("Id созданного проекта"))
    .errorOut(createProjectErrorOutput)

  // PATCH /api/projects/{projectId}
  private val updateProjectEndpoint = endpoint.patch
    .in("projects" / path[String]("projectId"))
    .in(jsonBody[UpdateProjectRequest].description("Данные для обновления проекта"))
    .out(jsonBody[ProjectResponse].description("Обновленный проект"))
    .errorOut(createProjectErrorOutput)

  // DELETE /api/projects/{projectId}
  private val deleteProjectEndpoint = endpoint.delete
    .in("projects" / path[String]("projectId"))
    .out(statusCode(sttp.model.StatusCode.NoContent).description("Проект успешно удален"))
    .errorOut(createProjectErrorOutput)

  // POST /api/project/{projectId}/status/{status}
  private val updateProjectStatusEndpoint = endpoint.post
    .in("project" / path[String]("projectId") / "status" / path[String]("status"))
    .out(statusCode(sttp.model.StatusCode.NoContent).description("Статус проекта успешно изменен"))
    .errorOut(createProjectErrorOutput)

  def publicEndpoints: List[AnyEndpoint] =
    List(getProjectEndpoint).map(_.tag("project"))

  def authedEndpoints: List[AnyEndpoint] =
    List(createProjectEndpoint, updateProjectEndpoint, deleteProjectEndpoint, updateProjectStatusEndpoint).map(_.tag("project"))

  def routes[F[_]: Async](
    projectService: ProjectService[F],
    tokensBuilder: TokensBuilder[F]
  ): HttpRoutes[F] =
    val getProjectsServer = getProjectEndpoint.serverLogic { projectIdStr =>
      val projectId = ProjectId.unsafe(projectIdStr)
      projectService
        .getProject(projectId)
        .value
        .map(_.leftMap(_.toTapir))
    }

    val postProjectServer = createProjectEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (adminId: UserId) => payload =>
        projectService
          .createProject(adminId, payload)
          .value
          .map(_.leftMap(_.toTapir))
      }

    val updateProjectServer = updateProjectEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (userId: UserId) => (projectIdStr, payload) =>
        val projectId = ProjectId.unsafe(projectIdStr)
        projectService
          .updateProject(userId, projectId, payload)
          .value
          .map(_.leftMap(_.toTapir))
      }

    val deleteProjectServer = deleteProjectEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (userId: UserId) => projectIdStr =>
        val projectId = ProjectId.unsafe(projectIdStr)
        projectService
          .deleteProject(userId, projectId)
          .value
          .map(_.leftMap(_.toTapir))
      }

    val updateProjectStatusServer = updateProjectStatusEndpoint
      .securityIn(accessCookieInput)
      .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (adminId: UserId) =>
        (projectIdStr, statusStr) =>
          val projectId = ProjectId.unsafe(projectIdStr)

          val targetStatusEither: Either[AppError, ProjectStatus] =
            ProjectStatus.fromString(statusStr)
              .filter(s => s == ProjectStatus.Approved || s == ProjectStatus.Rejected)
              .toRight(ValidationError.Invalid("INVALID_STATUS", "Invalid status. Allowed statuses are 'approved', 'rejected'"))

          targetStatusEither match
            case Left(error) =>
              appErrorToTapir(error).asLeft[Unit].pure[F]
            case Right(targetStatus) =>
              projectService
                .updateProjectStatus(adminId, projectId, targetStatus)
                .value
                .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(List(
      getProjectsServer,
      postProjectServer,
      updateProjectServer,
      deleteProjectServer,
      updateProjectStatusServer
    ))
