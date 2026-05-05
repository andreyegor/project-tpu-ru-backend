package ru.tpu.project.http.routes.partner

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.partner.{CreatePartnerRequest, CreatePartnerResponse, PartnerResponse, PartnerService}
import ru.tpu.project.http.common.TapirCommon.{appErrorToTapir, serverInterpreter}
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.partner.PartnerErrors.{createPartnerErrorOutput, getPartnerErrorOutput}
import ru.tpu.project.core.domain.common.id.NanoId

import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody
import cats.effect.Async
import cats.implicits.{toBifunctorOps, toFunctorOps}
import io.circe.generic.auto.deriveDecoder
import org.http4s.*

object PartnerRoutes:
  private val accessCookieInput = cookie[Option[SessionAccessToken]]("accessToken")

  // GET /api/partners/{partnerId}
  private val getPartnerEndpoint = endpoint.get
    .in("api" / "partners" / path[NanoId[16]]("partnerId"))
    .out(jsonBody[PartnerResponse])
    .errorOut(getPartnerErrorOutput)

  // POST /api/partners
  private val createPartnerEndpoint = endpoint.post
    .in("api" / "partners")
    .in(jsonBody[CreatePartnerRequest].description("Данные для создания партнера"))
    .out(jsonBody[CreatePartnerResponse].description("Созданный партнер"))
    .errorOut(createPartnerErrorOutput)

  def publicEndpoints: List[AnyEndpoint] =
    List(createPartnerEndpoint).map(_.tag("partner"))

  def authedEndpoints: List[AnyEndpoint] =
    List(createPartnerEndpoint).map(_.tag("partner"))

  def public[F[_]: Async](partnerService: PartnerService[F]): HttpRoutes[F] =
    val getPartnerServer = getPartnerEndpoint.serverLogic { partnerId =>
      partnerService.getPartner(partnerId).value.map(_.leftMap(appErrorToTapir))
    }
    serverInterpreter[F].toRoutes(List(getPartnerServer))

  def authed[F[_]: Async](
                           partnerService: PartnerService[F],
                           tokensBuilder: TokensBuilder[F]
                         ): HttpRoutes[F] =

    val postPartnerServer = createPartnerEndpoint
        .securityIn(accessCookieInput)
        .serverSecurityLogic(AuthenticationMiddleware.securityLogic(tokensBuilder))
      .serverLogic { (adminId: UserId) => payload =>
        partnerService
          .createPartner(adminId, payload)
          .value
          .map(_.leftMap(appErrorToTapir))
      }

    serverInterpreter[F].toRoutes(List(postPartnerServer))
