package ru.tpu.project.infra.client.meilisearch

import cats.data.EitherT
import cats.effect.Async
import cats.syntax.all.*
import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.syntax.*

import ru.tpu.project.core.algebra.client.search.ProjectSearchClient
import ru.tpu.project.core.algebra.client.search.ProjectSearchQuery
import ru.tpu.project.core.algebra.client.search.ProjectSearchResult
import ru.tpu.project.core.algebra.client.search.SearchSort
import ru.tpu.project.core.algebra.client.search.IndexStats
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.project.*
import ru.tpu.project.core.domain.project.ProjectId

object MeilisearchProjectClient:

  private case class MeiliStats(numberOfDocuments: Long, lastUpdate: Option[String])
  private object MeiliStats:
    given Decoder[MeiliStats] = deriveDecoder

  private case class ProjectDocument(
    id: String,
    status: String,
    tagIds: List[String],
    tagNames: List[String],
    roleTypeIds: List[String],
    userIds: List[Int],
    managerId: Int,
    createdAt: Long,
    title: String,
    description: String,
    problem: Option[String],
    goal: Option[String],
    mvp: List[String],
    context: Option[String],
    audience: Option[String],
    requirements: List[String],
    productVision: Option[String],
    projectGoal: Option[String],
    businessGoal: Option[String],
    metrics: List[String]
  )

  private object ProjectDocument:
    given Encoder[ProjectDocument] = deriveEncoder

    def from(p: Project): ProjectDocument =
      val tagIds      = p.tags.toList.map(_.tagId.value)
      val tagNames    = p.tags.toList.map(_.tagName.value)
      val roleTypeIds = p.roles.toList.map(_.roleType.id.value)
      val userIds     = p.roles.toList.flatMap(_.places.toList).map(_.value)
      val managerId   = p.ownerId.value
      p match
        case s: StudyProject => ProjectDocument(
          id = s.id.value, status = s.status.toString,
          tagIds = tagIds, tagNames = tagNames, roleTypeIds = roleTypeIds,
          userIds = userIds, managerId = managerId,
          createdAt = s.createdAt.toEpochMilli,
          title = s.meta.title.value, description = s.meta.description.value,
          problem = Some(s.prdMeta.problem.value), goal = Some(s.prdMeta.goal.value),
          mvp = s.prdMeta.mvp.value.map(_.value),
          context = None, audience = None, requirements = List.empty,
          productVision = None, projectGoal = None, businessGoal = None, metrics = List.empty
        )
        case c: CaseProject => ProjectDocument(
          id = c.id.value, status = c.status.toString,
          tagIds = tagIds, tagNames = tagNames, roleTypeIds = roleTypeIds,
          userIds = userIds, managerId = managerId,
          createdAt = c.createdAt.toEpochMilli,
          title = c.meta.title.value, description = c.meta.description.value,
          problem = Some(c.prdMeta.problem.value), goal = None,
          mvp = c.prdMeta.mvp.value.map(_.value),
          context = Some(c.prdMeta.context.value), audience = Some(c.prdMeta.audience.value),
          requirements = c.prdMeta.requirements.value.map(_.value),
          productVision = None, projectGoal = None, businessGoal = None, metrics = List.empty
        )
        case r: RealProject => ProjectDocument(
          id = r.id.value, status = r.status.toString,
          tagIds = tagIds, tagNames = tagNames, roleTypeIds = roleTypeIds,
          userIds = userIds, managerId = managerId,
          createdAt = r.createdAt.toEpochMilli,
          title = r.meta.title.value, description = r.meta.description.value,
          problem = None, goal = None, mvp = List.empty,
          context = None, audience = Some(r.prdMeta.audience.value),
          requirements = r.prdMeta.requirements.value.map(_.value),
          productVision = Some(r.prdMeta.productVision.value),
          projectGoal = Some(r.prdMeta.projectGoal.value),
          businessGoal = Some(r.prdMeta.businessGoal.value),
          metrics = r.prdMeta.metrics.value.map(_.value)
        )

  private case class SearchHit(id: String)
  private object SearchHit:
    given Decoder[SearchHit] = deriveDecoder

  private case class MeiliSearchResponse(hits: List[SearchHit], estimatedTotalHits: Long)
  private object MeiliSearchResponse:
    given Decoder[MeiliSearchResponse] = deriveDecoder

  private case class DocumentId(id: String)
  private object DocumentId:
    given Decoder[DocumentId] = deriveDecoder

  private case class DocumentsResponse(results: List[DocumentId], total: Long)
  private object DocumentsResponse:
    given Decoder[DocumentsResponse] = deriveDecoder

  private case class MeiliSearchRequest(
    q: String,
    filter: Option[String],
    sort: List[String],
    offset: Int,
    limit: Int,
    attributesToRetrieve: List[String]
  )
  private object MeiliSearchRequest:
    given Encoder[MeiliSearchRequest] = deriveEncoder

  private case class MeiliSettings(
    filterableAttributes: List[String],
    sortableAttributes: List[String],
    searchableAttributes: List[String]
  )
  private object MeiliSettings:
    given Encoder[MeiliSettings] = deriveEncoder

  private val settings = MeiliSettings(
    filterableAttributes = List("status", "tagIds", "roleTypeIds", "userIds", "managerId"),
    sortableAttributes = List("createdAt"),
    searchableAttributes = List(
      "title", "description", "tagNames",
      "problem", "goal", "mvp",
      "context", "audience", "requirements",
      "productVision", "projectGoal", "businessGoal", "metrics"
    )
  )

  def impl[F[_]: Async](
    raw: MeilisearchRawClient[F],
    indexName: String
  ): ProjectSearchClient[F] = new ProjectSearchClient[F]:

    override def setupIndex: F[Unit] =
      raw.patchSettings(indexName, settings.asJson)

    override def index(project: Project): EitherT[F, ClientError, Unit] =
      raw.postDocuments(indexName, List(ProjectDocument.from(project)).asJson)

    override def indexMany(projects: List[Project]): EitherT[F, ClientError, Unit] =
      if projects.isEmpty then EitherT.pure(())
      else raw.postDocuments(indexName, projects.map(ProjectDocument.from).asJson)

    override def delete(id: ProjectId): EitherT[F, ClientError, Unit] =
      raw.deleteDocument(indexName, id.value)

    override def search(query: ProjectSearchQuery): EitherT[F, ClientError, ProjectSearchResult] =
      val body = MeiliSearchRequest(
        q = query.q,
        filter = buildFilter(query),
        sort = buildSort(query.sort),
        offset = query.offset,
        limit = query.limit,
        attributesToRetrieve = List("id")
      )
      raw.search(indexName, body.asJson).flatMap { json =>
        EitherT.fromEither[F](
          json.as[MeiliSearchResponse]
            .leftMap(e => ClientError.InvalidJson("MEILI_INVALID_JSON", e.getMessage))
            .map(r => ProjectSearchResult(
              ids = r.hits.map(h => ProjectId.unsafe(h.id)),
              total = r.estimatedTotalHits
            ))
        )
      }

    override def getIndexStats: EitherT[F, ClientError, IndexStats] =
      raw.getStats(indexName).flatMap { json =>
        EitherT.fromEither[F](
          json.as[MeiliStats]
            .leftMap(e => ClientError.InvalidJson("MEILI_INVALID_JSON", e.getMessage))
            .map(s => IndexStats(s.numberOfDocuments, s.lastUpdate))
        )
      }

    override def getAllIds: EitherT[F, ClientError, List[ProjectId]] =
      val pageSize = 1000

      def fetchPage(offset: Int): EitherT[F, ClientError, DocumentsResponse] =
        raw.getDocuments(indexName, offset, pageSize, List("id")).flatMap { json =>
          EitherT.fromEither[F](
            json.as[DocumentsResponse]
              .leftMap(e => ClientError.InvalidJson("MEILI_INVALID_JSON", e.getMessage))
          )
        }

      def loop(offset: Int, acc: List[ProjectId]): EitherT[F, ClientError, List[ProjectId]] =
        fetchPage(offset).flatMap { page =>
          val nextAcc = acc ++ page.results.map(d => ProjectId.unsafe(d.id))
          if page.results.sizeIs < pageSize then EitherT.pure(nextAcc)
          else loop(offset + pageSize, nextAcc)
        }

      loop(0, List.empty)

    private def buildFilter(query: ProjectSearchQuery): Option[String] =
      val parts = List.concat(
        Option.when(query.statuses.nonEmpty) {
          val vals = query.statuses.map(s => s""""${s.toString}"""").mkString(", ")
          s"status IN [$vals]"
        }.toList,
        Option.when(query.tagIds.nonEmpty) {
          val vals = query.tagIds.map(t => s""""${t.value}"""").mkString(", ")
          s"tagIds IN [$vals]"
        }.toList,
        Option.when(query.roleTypeIds.nonEmpty) {
          val vals = query.roleTypeIds.map(r => s""""${r.value}"""").mkString(", ")
          s"roleTypeIds IN [$vals]"
        }.toList,
        Option.when(query.userIds.nonEmpty) {
          val vals = query.userIds.map(u => u.value.toString).mkString(", ")
          s"userIds IN [$vals]"
        }.toList,
        Option.when(query.managerIds.nonEmpty) {
          val vals = query.managerIds.map(m => m.value.toString).mkString(", ")
          s"managerId IN [$vals]"
        }.toList
      )
      Option.when(parts.nonEmpty)(parts.mkString(" AND "))

    private def buildSort(sort: SearchSort): List[String] = sort match
      case SearchSort.Relevance     => List.empty
      case SearchSort.CreatedAtAsc  => List("createdAt:asc")
      case SearchSort.CreatedAtDesc => List("createdAt:desc")
