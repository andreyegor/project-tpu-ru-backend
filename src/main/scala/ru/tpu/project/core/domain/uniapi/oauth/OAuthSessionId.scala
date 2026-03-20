package ru.tpu.project.core.domain.uniapi.oauth

import doobie.util.Get
import doobie.util.Put

opaque type OAuthSessionId = String
object OAuthSessionId:
  def apply(id: String): OAuthSessionId = id
  def random: OAuthSessionId = java.util.UUID.randomUUID().toString
  extension (id: OAuthSessionId)
    def value: String = id

  given Get[OAuthSessionId] = Get[String].map(OAuthSessionId(_))
  given Put[OAuthSessionId] = Put[String].contramap(_.value)
