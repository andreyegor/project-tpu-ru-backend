package ru.tpu.project.core.service.partner

import cats.data.EitherT
import cats.effect.Sync
import cats.implicits.toBifunctorOps

import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.partner.PartnerRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.error.AppError
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.error.ValidationError
import ru.tpu.project.core.domain.partner.ProjectPartner
import ru.tpu.project.core.domain.partner.ProjectPartnerId
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability
import ru.tpu.project.core.service.partner.PartnerResponse.fromPartner

trait PartnerService[F[_]]:
  def getPartner(id: NanoId[16]): EitherT[F, AppError, PartnerResponse]
  def createPartner(adminId: UserId, req: CreatePartnerRequest): EitherT[F, AppError, CreatePartnerResponse]

object PartnerService:
  def impl[F[_]: Sync](
    partnerRepo: PartnerRepository[F],
    userRepo: UserRepository[F]
  ): PartnerService[F] = new PartnerService[F]:

    override def getPartner(id: NanoId[16]): EitherT[F, AppError, PartnerResponse] =
      for {
        partnerOpt <- partnerRepo.find(id).leftWiden[AppError]
        partner <- EitherT.fromOption[F](
          partnerOpt,
          RepositoryError.NotFound("PARTNER_NOT_FOUND", "Partner not found"): AppError
        )
      } yield fromPartner(partner)

    override def createPartner(adminId: UserId, req: CreatePartnerRequest): EitherT[F, AppError, CreatePartnerResponse] =
      for {
        caps <- userRepo.findCapabilities(adminId).leftWiden[AppError]
        _ <- EitherT.cond[F](
          caps.contains(UserCapability.CanManagePartners),
          (),
          ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage partners"): AppError
        )

        partner = ProjectPartner(
          projectPartnerId = ProjectPartnerId.apply(NanoId.random[16], None),
          name = req.name,
          profilePicture = req.profilePicture
        )

        saved <- partnerRepo.create(partner).leftWiden[AppError]
      } yield CreatePartnerResponse(saved.projectPartnerId.value)
