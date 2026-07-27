package ru.tpu.project.http.routes.sprint

import cats.effect.Async
import cats.syntax.all.*
import org.http4s.HttpRoutes
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody

import ru.tpu.project.core.service.sprint.SprintResponse
import ru.tpu.project.core.service.sprint.SprintService
import ru.tpu.project.http.common.TapirCommon.serverInterpreter
import ru.tpu.project.http.openapi.OpenApiCommon.appErrorToTapir
import ru.tpu.project.http.routes.sprint.SprintErrors.getSprintErrorOutput

object SprintRoutes:

  // GET /api/sprints/current
  // Возвращает текущий активный спринт (или спринты, если их сейчас два на стыке).
  private val getCurrentSprintsEndpoint = endpoint.get
    .in("sprints" / "current")
    .out(jsonBody[List[SprintResponse]].description("Текущие активные спринты"))
    .errorOut(getSprintErrorOutput)

  // GET /api/sprints?year=2025&month=12
  // Если параметры не переданы, возвращаем спринты за текущий месяц по дефолту
  private val getSprintsEndpoint = endpoint.get
    .in("sprints")
    .in(query[Option[Int]]("year").description("Год (например, 2025)"))
    .in(query[Option[Int]]("month").description("Месяц (1-12)"))
    .out(jsonBody[List[SprintResponse]].description("Список спринтов за указанный период"))
    .errorOut(getSprintErrorOutput)

  def publicEndpoints: List[AnyEndpoint] =
    List(getCurrentSprintsEndpoint, getSprintsEndpoint).map(_.tag("sprint"))

  def authedEndpoints: List[AnyEndpoint] =
    Nil

  def public[F[_]: Async](sprintService: SprintService[F]): HttpRoutes[F] =
    val getCurrentSprintsServer = getCurrentSprintsEndpoint
      .serverLogic { _ =>
        sprintService
          .getCurrentSprints
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    val getSprintsServer = getSprintsEndpoint
      .serverLogic { (yearOpt, monthOpt) =>
        sprintService
          .getSprintsByMonth(yearOpt, monthOpt)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(List(getCurrentSprintsServer, getSprintsServer))

  def routes[F[_]: Async](sprintService: SprintService[F]): HttpRoutes[F] =
    public(sprintService)
