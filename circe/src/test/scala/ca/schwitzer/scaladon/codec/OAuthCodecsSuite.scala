package ca.schwitzer.scaladon.codec

import io.circe.parser.decode
import munit.FunSuite

import java.time.Instant

import ca.schwitzer.scaladon.codec.Codecs.given
import ca.schwitzer.scaladon.domain.{OAuthServerMetadata, OAuthToken, UserInfo}

class OAuthCodecsSuite extends FunSuite:

  test("a token decodes a UNIX-seconds created_at, a space-split scope and expires_in") {
    val json =
      """{"access_token":"abc","token_type":"Bearer","scope":"read write follow",
        |"created_at":1700000000,"expires_in":7200}""".stripMargin
    val token = decode[OAuthToken](json).toOption.get
    assertEquals(token.accessToken, "abc")
    assertEquals(token.tokenType, "Bearer")
    assertEquals(token.scope, List("read", "write", "follow"))
    assertEquals(token.createdAt, Instant.ofEpochSecond(1700000000L))
    assertEquals(token.expiresIn, Some(7200L))
  }

  test("a token also accepts an RFC 3339 created_at so a proxy does not break exchange") {
    val json =
      """{"access_token":"abc","token_type":"Bearer","scope":"read",
        |"created_at":"2023-11-14T22:13:20Z"}""".stripMargin
    val token = decode[OAuthToken](json).toOption.get
    assertEquals(token.createdAt, Instant.parse("2023-11-14T22:13:20Z"))
    assertEquals(token.expiresIn, None)
  }

  test("a token with a non-timestamp created_at fails decoding") {
    val nonTimestamp = """{"access_token":"a","token_type":"Bearer","scope":"read","created_at":true}"""
    val badString    = """{"access_token":"a","token_type":"Bearer","scope":"read","created_at":"not-a-timestamp"}"""
    assert(decode[OAuthToken](nonTimestamp).isLeft)
    assert(decode[OAuthToken](badString).isLeft)
  }

  test("a token drops empty entries when splitting scope") {
    val emptyScope = """{"access_token":"a","token_type":"Bearer","scope":"","created_at":1700000000}"""
    val multiSpace = """{"access_token":"a","token_type":"Bearer","scope":"read  write ","created_at":1700000000}"""
    assertEquals(decode[OAuthToken](emptyScope).toOption.get.scope, Nil)
    assertEquals(decode[OAuthToken](multiSpace).toOption.get.scope, List("read", "write"))
  }

  test("server metadata defaults omitted lists to Nil and optional endpoints to None") {
    val json =
      """{"issuer":"https://mastodon.social","authorization_endpoint":"https://x/auth",
        |"token_endpoint":"https://x/token"}""".stripMargin
    val metadata = decode[OAuthServerMetadata](json).toOption.get
    assertEquals(metadata.issuer, "https://mastodon.social")
    assertEquals(metadata.serviceDocumentation, None)
    assertEquals(metadata.appRegistrationEndpoint, None)
    assertEquals(metadata.revocationEndpoint, None)
    assertEquals(metadata.userinfoEndpoint, None)
    assertEquals(metadata.scopesSupported, Nil)
    assertEquals(metadata.codeChallengeMethodsSupported, Nil)
    assertEquals(metadata.promptValuesSupported, Nil)
  }

  test("server metadata decodes the capability lists a client branches on") {
    val json =
      """{"issuer":"https://mastodon.social","authorization_endpoint":"https://x/auth",
        |"token_endpoint":"https://x/token","app_registration_endpoint":"https://x/apps",
        |"scopes_supported":["read","write","profile"],
        |"grant_types_supported":["authorization_code","client_credentials"],
        |"code_challenge_methods_supported":["S256"]}""".stripMargin
    val metadata = decode[OAuthServerMetadata](json).toOption.get
    assertEquals(metadata.appRegistrationEndpoint, Some("https://x/apps"))
    assertEquals(metadata.scopesSupported, List("read", "write", "profile"))
    assertEquals(metadata.grantTypesSupported, List("authorization_code", "client_credentials"))
    assertEquals(metadata.codeChallengeMethodsSupported, List("S256"))
  }

  test("userinfo decodes the OIDC claims") {
    val json =
      """{"iss":"https://mastodon.social","sub":"https://mastodon.social/users/alice",
        |"name":"Alice","preferred_username":"alice","profile":"https://mastodon.social/@alice",
        |"picture":"https://mastodon.social/a.png"}""".stripMargin
    val info = decode[UserInfo](json).toOption.get
    assertEquals(info.issuer, "https://mastodon.social")
    assertEquals(info.subject, "https://mastodon.social/users/alice")
    assertEquals(info.preferredUsername, "alice")
    assertEquals(info.picture, "https://mastodon.social/a.png")
  }
