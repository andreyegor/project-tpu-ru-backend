package ru.tpu.project.core.service.partner

import cats.data.EitherT
import java.util.UUID

import cats.effect.Sync
import cats.implicits.toBifunctorOps
import ru.tpu.project.core.algebra.repository.UserRepository
import ru.tpu.project.core.algebra.repository.partner.PartnerRepository
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.{AppError, ValidationError}
import ru.tpu.project.core.domain.partner.{ProjectPartner, ProjectPartnerId}
import ru.tpu.project.core.domain.user.UserId
import ru.tpu.project.core.domain.user.roles.UserCapability

trait PartnerService[F[_]]:
  def findAll: EitherT[F, AppError, List[PartnerResponse]]
  def upsertPartner(adminId: UserId, req: CreatePartnerRequest): EitherT[F, AppError, PartnerResponse]

object PartnerService:
  def impl[F[_]: Sync](
            partnerRepo: PartnerRepository[F],
            userRepo: UserRepository[F]
          ): PartnerService[F] = new PartnerService[F]:

    override def findAll: EitherT[F, AppError, List[PartnerResponse]] =
      partnerRepo.findAll().map { partnersList =>
        partnersList.map { p =>
          PartnerResponse(p.projectPartnerId.value, p.name.value, p.profilePicture)
        }
      }.leftWiden[AppError]

    override def upsertPartner(adminId: UserId, req: CreatePartnerRequest): EitherT[F, AppError, PartnerResponse] =
      for {
        caps <- userRepo.findCapabilities(adminId).leftWiden[AppError]
        _ <- EitherT.cond[F](
          caps.contains(UserCapability.CanManagePartners),
          (),
          ValidationError.Invalid("INSUFFICIENT_PERMISSIONS", "You do not have permission to manage partners"): AppError
        )

        partner = ProjectPartner(

          projectPartnerId = ProjectPartnerId.apply(UUID.randomUUID(), None),
          name = SafeString.trust(req.name),
          profilePicture = None
        )

        saved <- partnerRepo.createOrUpdate(partner).leftWiden[AppError]
      } yield PartnerResponse(saved.projectPartnerId.value, saved.name.value, saved.profilePicture)
