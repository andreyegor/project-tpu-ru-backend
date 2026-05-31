package ru.tpu.project.infra.repository

import cats.data.EitherT
import cats.effect.Async
import doobie.Transactor
import doobie.implicits.*

import ru.tpu.project.core.algebra.repository.partner.PartnerRepository
import ru.tpu.project.core.domain.common.id.NanoId
import ru.tpu.project.core.domain.common.strings.Link
import ru.tpu.project.core.domain.common.strings.SafeString
import ru.tpu.project.core.domain.error.RepositoryError
import ru.tpu.project.core.domain.partner.ProjectPartner
import ru.tpu.project.core.domain.partner.ProjectPartnerId

object PartnerDoobie:
  def impl[F[_]: Async](xa: Transactor[F]): PartnerRepository[F] =
    val runDoobie = RunDoobie.impl[F](xa)

    new PartnerRepository[F]:

      override def find(id: NanoId[16]): EitherT[F, RepositoryError, Option[ProjectPartner]] =
        val query = sql"""
    SELECT partner_id, name, profile_picture_link
    FROM project_partners
    WHERE partner_id = $id
  """.query[(NanoId[16], String, Option[String])]
          .map { case (id, nameStr, picLinkOpt) =>
            ProjectPartner(
              projectPartnerId = ProjectPartnerId(id, None),
              name = SafeString.trust[0, 127](nameStr),

              profilePicture = picLinkOpt.map(str => Link.trust(str))
            )
          }
          .option

        runDoobie(query)

      override def create(p: ProjectPartner): EitherT[F, RepositoryError, ProjectPartner] =
        val query = sql"""
          INSERT INTO project_partners (partner_id, name, profile_picture_link)
          VALUES (${p.projectPartnerId.value}, ${p.name.value}, ${p.profilePicture.map(_.value)})
          ON CONFLICT (partner_id) DO UPDATE
          SET name = EXCLUDED.name,
              profile_picture_link = EXCLUDED.profile_picture_link
        """.update.run
        runDoobie(query).map(_ => p)
