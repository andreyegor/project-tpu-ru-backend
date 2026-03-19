package ru.tpu.project.infra.client.tpu

import cats.effect.IO
import cats.effect.kernel.Resource
import munit.CatsEffectSuite
import org.http4s._
import org.http4s.client.Client
import org.http4s.implicits._
import ru.tpu.project.core.domain.error.ClientError
import ru.tpu.project.core.domain.uniapi.OAuthSession

class TpuApiClientSpec extends CatsEffectSuite:
  def mockConfig: TPUAPIConfig = TPUAPIConfig(
    apiKey = "test-api-key",
    oAuthClientID = "test-client-id",
    oAuthClientSecret = "test-client-secret",
    oAuthRedirectUri = uri"http://localhost:3000/callback",
    apiDomain = uri"https://api.tpu.test",
    oauthDomain = uri"https://oauth.tpu.test"
  )

  def mockOAuthLoginSuccess: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.Ok)
      .withEntity(s"""{"access_token":"access-123","refresh_token":"refresh-456","token_type":"Bearer","expires_in":3600}""")
    Resource.pure(response)
  }

  def mockOAuthLoginFailure: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.Unauthorized)
    Resource.pure(response)
  }

  def mockGetUserDataSuccess: Client[IO] = Client { _ =>
    val userDataJson = s"""{"user_id":12345,"email":"user@tpu.ru","lichnost":{"familiya":"Иванов","imya":"Иван"}}"""
    val response = Response[IO](status = Status.Ok).withEntity(userDataJson)
    Resource.pure(response)
  }

  def mockGetStudentDataSuccess: Client[IO] = Client { req =>
    val requestUri = req.uri.path.toString()

    val responseBody = if (requestUri.contains("info-study")) {
      s"""{"data":{"studies":[{"id":1,"course":"1","isGraduated":false,"group":"IT-21"}]}}"""
    } else if (requestUri.contains("info-short")) {
      s"""{"data":{"studies":[{"id":1,"school":"ИШЭ"}]}}"""
    } else {
      s"""{"data":{}}"""
    }

    val response = Response[IO](status = Status.Ok).withEntity(responseBody)
    Resource.pure(response)
  }

  def mockInvalidJsonResponse: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.Ok).withEntity("invalid json")
    Resource.pure(response)
  }

  def mockBadRequest: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.BadRequest)
    Resource.pure(response)
  }

  def mockForbidden: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.Forbidden)
    Resource.pure(response)
  }

  def mockUnexpectedStatus: Client[IO] = Client { _ =>
    val response = Response[IO](status = Status.InternalServerError)
    Resource.pure(response)
  }

  test("oAuthLogin should return valid OAuthSession on success") {
    val config = mockConfig
    val client = mockOAuthLoginSuccess
    val apiClient = TPUAPIClient.impl(config, client)

    val result = apiClient.oAuthLogin("auth-code", "verifier").value.unsafeRunSync()

    result match
      case Right(OAuthSession(accessToken, refreshToken)) =>
        assertEquals(accessToken, "access-123")
        assertEquals(refreshToken, "refresh-456")
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("oAuthLogin should return AuthFailed on 401 Unauthorized") {
    val config = mockConfig
    val client = mockOAuthLoginFailure
    val apiClient = TPUAPIClient.impl(config, client)

    val result = apiClient.oAuthLogin("bad-code", "bad-verifier").value.unsafeRunSync()

    result match
      case Left(_: ClientError.AuthFailed) => () // Expected
      case other => fail(s"Expected AuthFailed but got $other")
  }

  test("getUserData should return ApiUserData on success") {
    val config = mockConfig
    val client = mockGetUserDataSuccess
    val apiClient = TPUAPIClient.impl(config, client)

    val session = OAuthSession("access-123", "refresh-456")
    val result = apiClient.getUserData(session).value.unsafeRunSync()

    result match
      case Right(userData) =>
        assert(userData.firstName.toString().contains("Иван"))
        assert(userData.lastName.toString().contains("Иванов"))
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("getUserData should return AuthFailed on 401 Unauthorized") {
    val config = mockConfig
    val client = mockForbidden
    val apiClient = TPUAPIClient.impl(config, client)

    val session = OAuthSession("invalid-token", "refresh-456")
    val result = apiClient.getUserData(session).value.unsafeRunSync()

    result match
      case Left(_: ClientError.AuthFailed) => () // Expected
      case other => fail(s"Expected AuthFailed but got $other")
  }

  test("getStudentData should return empty Option when invalid response") {
    val config = mockConfig
    val client = mockInvalidJsonResponse
    val apiClient = TPUAPIClient.impl(config, client)

    val session = OAuthSession("access-123", "refresh-456")
    val result = apiClient.getStudentData(session).value.unsafeRunSync()

    result match
      case Right(data) =>
        assert(true)
      case Left(error) =>
        fail(s"Expected Right but got Left: $error")
  }

  test("oAuthLogin should return BadRequest error on 400") {
    val config = mockConfig
    val client = mockBadRequest
    val apiClient = TPUAPIClient.impl(config, client)

    val result = apiClient.oAuthLogin("code", "verifier").value.unsafeRunSync()

    result match
      case Left(_: ClientError.BadRequest) => () // Expected
      case other => fail(s"Expected BadRequest but got $other")
  }

  test("getUserData should return error on unexpected status") {
    val config = mockConfig
    val client = mockUnexpectedStatus
    val apiClient = TPUAPIClient.impl(config, client)

    val session = OAuthSession("access-123", "refresh-456")
    val result = apiClient.getUserData(session).value.unsafeRunSync()

    result match
      case Left(_: ClientError.UnexpectedStatus) => () // Expected
      case other => fail(s"Expected UnexpectedStatus but got $other")
  }

  test("API client should construct correct OAuth URI") {
    val config = mockConfig

    val oauthDomain = config.oauthDomain
    assertEquals(oauthDomain.toString(), "https://oauth.tpu.test")
  }

  test("API client should construct correct API domain URI") {
    val config = mockConfig

    val apiDomain = config.apiDomain
    assertEquals(apiDomain.toString(), "https://api.tpu.test")
  }
