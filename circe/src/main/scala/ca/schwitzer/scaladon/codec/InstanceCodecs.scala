package ca.schwitzer.scaladon.codec

import io.circe.*

import ca.schwitzer.scaladon.domain.*

import DecoderSupport.*

trait InstanceCodecs extends PrimitiveCodecs:

  given Decoder[TimelineAccess] =
    Decoder.decodeString.emap(value => TimelineAccess.fromWire(value).toRight(s"Unknown timeline access '$value'"))

  given Decoder[FeedAccess] = Decoder.forProduct2("local", "remote")(FeedAccess.apply)

  given Decoder[TimelinesAccess] = Decoder.forProduct3(
    "live_feeds",
    "hashtag_feeds",
    "trending_link_feeds"
  )(TimelinesAccess.apply)

  given Decoder[InstanceUrls] = Decoder.instance { cursor =>
    for
      streaming <- cursor.get[String]("streaming")
      status    <- cursor.get[Option[String]]("status")
      about     <- cursor.get[String]("about")
      privacy   <- cursor.get[Option[String]]("privacy_policy")
      terms     <- cursor.get[Option[String]]("terms_of_service")
    yield InstanceUrls(streaming, status, about, privacy, terms)
  }

  given Decoder[VapidConfiguration] = Decoder.forProduct1("public_key")(VapidConfiguration.apply)

  given Decoder[AccountsConfiguration] = Decoder.forProduct9(
    "max_display_name_length",
    "max_note_length",
    "max_avatar_description_length",
    "max_header_description_length",
    "max_featured_tags",
    "max_pinned_statuses",
    "max_profile_fields",
    "profile_field_name_limit",
    "profile_field_value_limit"
  )(AccountsConfiguration.apply)

  given Decoder[StatusesConfiguration] = Decoder.forProduct3(
    "max_characters",
    "max_media_attachments",
    "characters_reserved_per_url"
  )(StatusesConfiguration.apply)

  given Decoder[MediaConfiguration] = Decoder.forProduct7(
    "description_limit",
    "supported_mime_types",
    "image_size_limit",
    "image_matrix_limit",
    "video_size_limit",
    "video_matrix_limit",
    "video_frame_rate_limit"
  )(MediaConfiguration.apply)

  given Decoder[PollsConfiguration] = Decoder.forProduct4(
    "max_options",
    "max_characters_per_option",
    "min_expiration",
    "max_expiration"
  )(PollsConfiguration.apply)

  given Decoder[TranslationConfiguration] = Decoder.forProduct1("enabled")(TranslationConfiguration.apply)

  given Decoder[CollectionsConfiguration] = Decoder.forProduct3(
    "max_items",
    "max_name_length",
    "max_description_length"
  )(CollectionsConfiguration.apply)

  given Decoder[InstanceConfiguration] = Decoder.instance { cursor =>
    for
      urls        <- cursor.get[InstanceUrls]("urls")
      vapid       <- cursor.get[VapidConfiguration]("vapid")
      accounts    <- cursor.get[AccountsConfiguration]("accounts")
      statuses    <- cursor.get[StatusesConfiguration]("statuses")
      media       <- cursor.get[MediaConfiguration]("media_attachments")
      polls       <- cursor.get[PollsConfiguration]("polls")
      translation <- cursor.get[TranslationConfiguration]("translation")
      timelines   <- cursor.get[TimelinesAccess]("timelines_access")
      limited     <- cursor.get[Boolean]("limited_federation")
      collections <- cursor.get[CollectionsConfiguration]("collections")
    yield InstanceConfiguration(
      urls = urls,
      vapid = vapid,
      accounts = accounts,
      statuses = statuses,
      mediaAttachments = media,
      polls = polls,
      translation = translation,
      timelinesAccess = timelines,
      limitedFederation = limited,
      collections = collections
    )
  }

  given Decoder[Registrations] = Decoder.instance { cursor =>
    for
      enabled          <- cursor.get[Boolean]("enabled")
      approvalRequired <- cursor.get[Boolean]("approval_required")
      reasonRequired   <- flag(cursor, "reason_required")
      minAge           <- cursor.get[Option[Int]]("min_age")
      message          <- cursor.get[Option[String]]("message")
      url              <- cursor.get[Option[String]]("url")
      oauth            <- flag(cursor, "oauth")
    yield Registrations(
      enabled = enabled,
      approvalRequired = approvalRequired,
      reasonRequired = reasonRequired,
      minAge = minAge,
      message = message,
      url = url,
      oauth = oauth
    )
  }

  given Decoder[ApiVersions] = Decoder.forProduct1("mastodon")(ApiVersions.apply)

  given Decoder[Instance] = Decoder.instance { cursor =>
    for
      domain        <- cursor.get[String]("domain")
      title         <- cursor.get[String]("title")
      version       <- cursor.get[String]("version")
      sourceUrl     <- cursor.get[String]("source_url")
      description   <- cursor.get[String]("description")
      apiVersions   <- cursor.get[ApiVersions]("api_versions")
      registrations <- cursor.get[Registrations]("registrations")
      configuration <- cursor.get[InstanceConfiguration]("configuration")
      contactEmail  <- cursor.get[Option[Json]]("contact").flatMap {
        case Some(json) => json.hcursor.get[Option[String]]("email")
        case None       => Right(None)
      }
    yield Instance(
      domain = domain,
      title = title,
      version = version,
      sourceUrl = sourceUrl,
      description = description,
      apiVersions = apiVersions,
      registrations = registrations,
      configuration = configuration,
      contactEmail = contactEmail
    )
  }
