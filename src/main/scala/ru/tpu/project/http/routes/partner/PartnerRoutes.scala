package ru.tpu.project.http.routes.partner

import ru.tpu.project.core.algebra.crypto.TokensBuilder
import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.service.partner.{CreatePartnerRequest, PartnerResponse, PartnerService}
import ru.tpu.project.http.common.TapirCommon.{appErrorToTapir, serverInterpreter}
import ru.tpu.project.http.middleware.AuthenticationMiddleware
import ru.tpu.project.http.routes.partner.PartnerErrors.{createPartnerErrorOutput, getPartnerErrorOutput}
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody
import cats.effect.Async
import cats.implicits.{toBifunctorOps, toFunctorOps}
import org.http4s.*

object PartnerRoutes:
  private val accessCookieInput = cookie[Option[SessionAccessToken]]("accessToken")

  // GET /api/partners
  private val getPartnersEndpoint = endpoint.get
    .in("api" / "partners")
    .out(jsonBody[List[PartnerResponse]])
    .errorOut(getPartnerErrorOutput)

  // POST /api/partners
  private val createPartnerEndpoint = endpoint.post
    .in("api" / "partners")
    .in(jsonBody[CreatePartnerRequest].description("Данные для создания партнера"))
    .out(jsonBody[PartnerResponse].description("Созданный партнер"))
    .errorOut(createPartnerErrorOutput)

  def public[F[_]: Async](partnerService: PartnerService[F]): HttpRoutes[F] =
    val getPartnersServer = getPartnersEndpoint.serverLogic { _ =>
      partnerService.findAll.value.map(_.leftMap(appErrorToTapir))

    }
    serverInterpreter[F].toRoutes(List(getPartnersServer))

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
