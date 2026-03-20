package ru.tpu.project.core.algebra.http

import ru.tpu.project.core.domain.session.SessionAccessToken
import ru.tpu.project.core.domain.session.SessionRefreshToken

import org.http4s.Request
import org.http4s.ResponseCookie

trait SecurityCookiesProvider:
  def createAccessCookie(token: SessionAccessToken): ResponseCookie
  def createRefreshCookie(token: SessionRefreshToken): ResponseCookie
  def findAccessCookie(request: Request[?]): Option[SessionAccessToken]
  def findRefreshCookie(request: Request[?]): Option[SessionRefreshToken]
  def deleteAccesCookie: ResponseCookie
  def deleteRefreshCookie: ResponseCookie
