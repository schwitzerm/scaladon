package ca.schwitzer.scaladon.codec

import io.circe.parser.decode
import munit.FunSuite

import ca.schwitzer.scaladon.codec.Codecs.given
import ca.schwitzer.scaladon.domain.{Instance, InstanceUrls, Registrations, TimelineAccess}

class InstanceCodecsSuite extends FunSuite:

  /** Trimmed from the documented `GET /api/v2/instance` payload: string ids, snake_case keys, the 4.5
    * `timelines_access` block and the 5.0 `collections` limits.
    */
  private def instancePayload(contactJson: String): String =
    s"""{
       |  "domain": "mastodon.social",
       |  "title": "Mastodon",
       |  "version": "4.6.0",
       |  "source_url": "https://github.com/mastodon/mastodon",
       |  "description": "The original server",
       |  "api_versions": { "mastodon": 12 },
       |  "registrations": {
       |    "enabled": true,
       |    "approval_required": false,
       |    "reason_required": true,
       |    "min_age": 16,
       |    "message": "welcome",
       |    "url": "https://mastodon.social/about",
       |    "oauth": true
       |  },
       |  "configuration": {
       |    "urls": {
       |      "streaming": "wss://mastodon.social",
       |      "status": "https://status.mastodon.social",
       |      "about": "https://mastodon.social/about",
       |      "privacy_policy": "https://mastodon.social/privacy-policy",
       |      "terms_of_service": "https://mastodon.social/terms"
       |    },
       |    "vapid": { "public_key": "BCk-QqERU8" },
       |    "accounts": {
       |      "max_display_name_length": 30,
       |      "max_note_length": 500,
       |      "max_avatar_description_length": 1500,
       |      "max_header_description_length": 1500,
       |      "max_featured_tags": 10,
       |      "max_pinned_statuses": 5,
       |      "max_profile_fields": 6,
       |      "profile_field_name_limit": 255,
       |      "profile_field_value_limit": 255
       |    },
       |    "statuses": {
       |      "max_characters": 500,
       |      "max_media_attachments": 4,
       |      "characters_reserved_per_url": 23
       |    },
       |    "media_attachments": {
       |      "description_limit": 1500,
       |      "supported_mime_types": ["image/png", "image/jpeg"],
       |      "image_size_limit": 10485760,
       |      "image_matrix_limit": 16777216,
       |      "video_size_limit": 41943040,
       |      "video_matrix_limit": 2304000,
       |      "video_frame_rate_limit": 60
       |    },
       |    "polls": {
       |      "max_options": 4,
       |      "max_characters_per_option": 50,
       |      "min_expiration": 300,
       |      "max_expiration": 2629746
       |    },
       |    "translation": { "enabled": true },
       |    "timelines_access": {
       |      "live_feeds": { "local": "public", "remote": "disabled" },
       |      "hashtag_feeds": { "local": "authenticated", "remote": "public" },
       |      "trending_link_feeds": { "local": "public", "remote": "public" }
       |    },
       |    "limited_federation": false,
       |    "collections": { "max_items": 25, "max_name_length": 100, "max_description_length": 200 }
       |  },
       |  "contact": $contactJson
       |}""".stripMargin

  test("an instance decodes its nested configuration and contact email") {
    val instance = decode[Instance](instancePayload("""{ "email": "admin@mastodon.social" }""")).toOption.get
    assertEquals(instance.domain, "mastodon.social")
    assertEquals(instance.apiVersions.mastodon, 12)
    assertEquals(instance.contactEmail, Some("admin@mastodon.social"))
    assertEquals(instance.registrations.reasonRequired, true)
    assertEquals(instance.registrations.oauth, true)
    assertEquals(instance.configuration.translation.enabled, true)
    assertEquals(instance.configuration.timelinesAccess.liveFeeds.remote, TimelineAccess.Disabled)
    assertEquals(instance.configuration.timelinesAccess.hashtagFeeds.local, TimelineAccess.Authenticated)
    assertEquals(instance.configuration.mediaAttachments.supportedMimeTypes, List("image/png", "image/jpeg"))
    assertEquals(instance.configuration.collections.maxItems, 25)
    assertEquals(instance.configuration.limitedFederation, false)
  }

  test("a null contact decodes to no email") {
    val instance = decode[Instance](instancePayload("null")).toOption.get
    assertEquals(instance.contactEmail, None)
  }

  test("registrations default the not-yet-sent flags to false and absent optionals to None") {
    val registrations = decode[Registrations]("""{"enabled": true, "approval_required": false}""").toOption.get
    assertEquals(registrations.reasonRequired, false)
    assertEquals(registrations.oauth, false)
    assertEquals(registrations.minAge, None)
    assertEquals(registrations.message, None)
    assertEquals(registrations.url, None)
  }

  test("instance urls with null optionals decode to None") {
    val json =
      """{"streaming":"wss://x","status":null,"about":"https://x/about",
        |"privacy_policy":null,"terms_of_service":null}""".stripMargin
    val urls = decode[InstanceUrls](json).toOption.get
    assertEquals(urls.streaming, "wss://x")
    assertEquals(urls.status, None)
    assertEquals(urls.privacyPolicy, None)
    assertEquals(urls.termsOfService, None)
  }

  test("an unknown timeline access fails decoding") {
    assert(decode[TimelineAccess]("\"private\"").isLeft)
  }
