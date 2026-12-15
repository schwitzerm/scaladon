package ca.schwitzer.scaladon.codec

import io.circe.*

import ca.schwitzer.scaladon.domain.*

import DecoderSupport.*

trait AccountCodecs extends PrimitiveCodecs:

  given Decoder[Account] = accountDecoder

  /** Recursive because `moved` embeds another account. Optional fields that Mastodon omits in some states default only
    * when the wire type is a plain boolean/integer; tri-state flags stay `Option`. `last_status_at` is a date
    * (`2019-11-17`) on the wire since Mastodon 3.1, so it goes through the date-or-datetime parser rather than the
    * strict `Instant` decoder.
    */
  private lazy val accountDecoder: Decoder[Account] = Decoder.instance { cursor =>
    for
      id                <- cursor.get[Id]("id")
      username          <- cursor.get[String]("username")
      acct              <- cursor.get[String]("acct")
      displayName       <- cursor.get[String]("display_name")
      note              <- cursor.get[String]("note")
      url               <- cursor.get[Option[String]]("url").map(_.filter(_.nonEmpty))
      uri               <- cursor.get[Option[String]]("uri").map(_.filter(_.nonEmpty))
      avatar            <- cursor.get[String]("avatar")
      avatarStatic      <- cursor.get[Option[String]]("avatar_static").map(_.filter(_.nonEmpty))
      avatarDescription <- cursor.get[Option[String]]("avatar_description").map(_.filter(_.nonEmpty))
      header            <- cursor.get[String]("header")
      headerStatic      <- cursor.get[Option[String]]("header_static").map(_.filter(_.nonEmpty))
      headerDescription <- cursor.get[Option[String]]("header_description").map(_.filter(_.nonEmpty))
      locked            <- flag(cursor, "locked")
      bot               <- flag(cursor, "bot")
      group             <- flag(cursor, "group")
      discoverable      <- cursor.get[Option[Boolean]]("discoverable")
      indexable         <- flag(cursor, "indexable")
      noindex           <- cursor.get[Option[Boolean]]("noindex")
      moved             <- DecoderSupport.optionalEntity[Account](cursor, "moved")
      memorial          <- cursor.get[Option[Boolean]]("memorial")
      suspended         <- cursor.get[Option[Boolean]]("suspended")
      limited           <- cursor.get[Option[Boolean]]("limited")
      createdAt         <- requiredTimestamp(cursor, "created_at")
      lastStatusAt      <- optionalTimestamp(cursor, "last_status_at")
      statusesCount     <- count(cursor, "statuses_count")
      followersCount    <- count(cursor, "followers_count")
      followingCount    <- count(cursor, "following_count")
      hideCollections   <- cursor.get[Option[Boolean]]("hide_collections")
      showMedia         <- flag(cursor, "show_media")
      showMediaReplies  <- flag(cursor, "show_media_replies")
      showFeatured      <- flag(cursor, "show_featured")
      fields            <- cursor.get[Option[List[AccountField]]]("fields").map(_.getOrElse(Nil))
      invalidHandle     <- cursor.get[Option[Boolean]]("invalid_handle")
    yield Account(
      id = id,
      username = username,
      acct = acct,
      displayName = displayName,
      note = note,
      url = url,
      uri = uri,
      avatar = avatar,
      avatarStatic = avatarStatic,
      avatarDescription = avatarDescription,
      header = header,
      headerStatic = headerStatic,
      headerDescription = headerDescription,
      locked = locked,
      bot = bot,
      group = group,
      discoverable = discoverable,
      indexable = indexable,
      noindex = noindex,
      moved = moved,
      memorial = memorial,
      suspended = suspended,
      limited = limited,
      createdAt = createdAt,
      lastStatusAt = lastStatusAt,
      statusesCount = statusesCount,
      followersCount = followersCount,
      followingCount = followingCount,
      hideCollections = hideCollections,
      showMedia = showMedia,
      showMediaReplies = showMediaReplies,
      showFeatured = showFeatured,
      fields = fields,
      invalidHandle = invalidHandle
    )
  }

  given Decoder[AccountField] = fieldDecoder(AccountField.apply)

  given Decoder[AccountRole] = Decoder.instance { cursor =>
    for
      id    <- cursor.get[Id]("id")
      name  <- cursor.get[String]("name")
      color <- cursor.get[Option[String]]("color").map(_.getOrElse(""))
    yield AccountRole(id, name, color)
  }

  given Decoder[AccountSource] = Decoder.instance { cursor =>
    for
      privacy            <- cursor.get[Visibility]("privacy")
      sensitive          <- flag(cursor, "sensitive")
      spoilerField       <- flag(cursor, "spoiler_field")
      language           <- cursor.get[Option[String]]("language").map(_.filter(_.nonEmpty))
      note               <- cursor.get[String]("note")
      fields             <- cursor.get[Option[List[AccountField]]]("fields").map(_.getOrElse(Nil))
      followRequests     <- count(cursor, "follow_requests_count")
      hideCollections    <- cursor.get[Option[Boolean]]("hide_collections")
      discoverable       <- cursor.get[Option[Boolean]]("discoverable")
      indexable          <- flag(cursor, "indexable")
      attributionDomains <- cursor.get[Option[List[String]]]("attribution_domains").map(_.getOrElse(Nil))
      quotePolicy        <- cursor.get[Option[String]]("quote_policy")
    yield AccountSource(
      privacy = privacy,
      sensitive = sensitive,
      spoilerField = spoilerField,
      language = language,
      note = note,
      fields = fields,
      followRequestsCount = followRequests,
      hideCollections = hideCollections,
      discoverable = discoverable,
      indexable = indexable,
      attributionDomains = attributionDomains,
      quotePolicy = quotePolicy
    )
  }

  given Decoder[AccountStateError] = Decoder.decodeString.emap(value =>
    AccountStateError.fromWire(value).toRight(s"Unknown account state error code '$value'")
  )

  given Decoder[AccountState] = Decoder.instance { cursor =>
    for
      functional <- flag(cursor, "functional")
      confirmed  <- flag(cursor, "confirmed")
      approved   <- flag(cursor, "approved")
      error      <- cursor.get[Option[String]]("error").map(_.filter(_.nonEmpty))
      errorCode  <- cursor.get[Option[AccountStateError]]("error_code")
    yield AccountState(functional, confirmed, approved, error, errorCode)
  }

  given Decoder[CredentialAccount] = Decoder.instance { cursor =>
    for
      account <- accountDecoder(cursor)
      source  <- cursor.get[AccountSource]("source")
      role    <- cursor.get[Option[AccountRole]]("role")
      state   <- cursor.get[Option[AccountState]]("state")
    yield CredentialAccount(account, source, role, state)
  }

  given Decoder[Relationship] = Decoder.instance { cursor =>
    for
      id                  <- cursor.get[Id]("id")
      following           <- flag(cursor, "following")
      showingReblogs      <- flag(cursor, "showing_reblogs")
      notifying           <- flag(cursor, "notifying")
      languages           <- cursor.get[Option[List[String]]]("languages")
      followedBy          <- flag(cursor, "followed_by")
      blocking            <- flag(cursor, "blocking")
      blockedBy           <- flag(cursor, "blocked_by")
      muting              <- flag(cursor, "muting")
      mutingNotifications <- flag(cursor, "muting_notifications")
      mutingExpiresAt     <- optionalTimestamp(cursor, "muting_expires_at")
      requested           <- flag(cursor, "requested")
      requestedBy         <- flag(cursor, "requested_by")
      domainBlocking      <- flag(cursor, "domain_blocking")
      endorsed            <- flag(cursor, "endorsed")
      note                <- cursor.get[Option[String]]("note").map(_.getOrElse(""))
    yield Relationship(
      id = id,
      following = following,
      showingReblogs = showingReblogs,
      notifying = notifying,
      languages = languages,
      followedBy = followedBy,
      blocking = blocking,
      blockedBy = blockedBy,
      muting = muting,
      mutingNotifications = mutingNotifications,
      mutingExpiresAt = mutingExpiresAt,
      requested = requested,
      requestedBy = requestedBy,
      domainBlocking = domainBlocking,
      endorsed = endorsed,
      note = note
    )
  }

  given Decoder[ProfileField] = fieldDecoder(ProfileField.apply)

  given Decoder[Profile] = Decoder.instance { cursor =>
    for
      id                 <- cursor.get[Id]("id")
      displayName        <- cursor.get[String]("display_name")
      note               <- cursor.get[String]("note")
      fields             <- cursor.get[Option[List[ProfileField]]]("fields").map(_.getOrElse(Nil))
      avatar             <- cursor.get[Option[String]]("avatar").map(_.filter(_.nonEmpty))
      avatarStatic       <- cursor.get[Option[String]]("avatar_static").map(_.filter(_.nonEmpty))
      avatarDescription  <- cursor.get[Option[String]]("avatar_description").map(_.getOrElse(""))
      header             <- cursor.get[Option[String]]("header").map(_.filter(_.nonEmpty))
      headerStatic       <- cursor.get[Option[String]]("header_static").map(_.filter(_.nonEmpty))
      headerDescription  <- cursor.get[Option[String]]("header_description").map(_.getOrElse(""))
      locked             <- flag(cursor, "locked")
      bot                <- flag(cursor, "bot")
      hideCollections    <- cursor.get[Option[Boolean]]("hide_collections")
      discoverable       <- cursor.get[Option[Boolean]]("discoverable")
      indexable          <- flag(cursor, "indexable")
      showMedia          <- flag(cursor, "show_media")
      showMediaReplies   <- flag(cursor, "show_media_replies")
      showFeatured       <- flag(cursor, "show_featured")
      attributionDomains <- cursor.get[Option[List[String]]]("attribution_domains").map(_.getOrElse(Nil))
      formattedNote      <- cursor.get[Option[String]]("formatted_note").map(_.filter(_.nonEmpty))
      formattedFields    <- cursor.get[Option[List[ProfileField]]]("formatted_fields").map(_.getOrElse(Nil))
    yield Profile(
      id = id,
      displayName = displayName,
      note = note,
      fields = fields,
      avatar = avatar,
      avatarStatic = avatarStatic,
      avatarDescription = avatarDescription,
      header = header,
      headerStatic = headerStatic,
      headerDescription = headerDescription,
      locked = locked,
      bot = bot,
      hideCollections = hideCollections,
      discoverable = discoverable,
      indexable = indexable,
      showMedia = showMedia,
      showMediaReplies = showMediaReplies,
      showFeatured = showFeatured,
      attributionDomains = attributionDomains,
      formattedNote = formattedNote,
      formattedFields = formattedFields
    )
  }
