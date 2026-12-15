package ca.schwitzer.scaladon.codec

import java.time.Instant

import io.circe.*

import ca.schwitzer.scaladon.domain.*

import DecoderSupport.*

trait StatusCodecs extends MediaCodecs with AccountCodecs with SharedEntityCodecs:

  given Decoder[Status] = status

  /** Recursive because `reblog` and `quote` embed other statuses; a `lazy val` lets the decoder refer to itself and to
    * the quote decoder declared in the statuses block at the end of the object.
    */
  private lazy val status: Decoder[Status] = Decoder.instance { cursor =>
    for
      id                 <- cursor.get[Id]("id")
      uri                <- cursor.get[String]("uri")
      url                <- cursor.get[Option[String]]("url").map(_.filter(_.nonEmpty))
      account            <- cursor.get[Account]("account")
      content            <- cursor.get[String]("content")
      createdAt          <- cursor.get[Instant]("created_at")
      visibility         <- cursor.get[Visibility]("visibility")
      inReplyToId        <- cursor.get[Option[Id]]("in_reply_to_id")
      inReplyToAccountId <- cursor.get[Option[Id]]("in_reply_to_account_id")
      spoilerText        <- cursor.get[Option[String]]("spoiler_text").map(_.filter(_.nonEmpty))
      sensitive          <- flag(cursor, "sensitive")
      reblogJson         <- cursor.get[Option[Json]]("reblog")
      reblog             <- DecoderSupport.decodeOption[Status](reblogJson)
      repliesCount       <- count(cursor, "replies_count")
      reblogsCount       <- cursor.get[Int]("reblogs_count")
      favouritesCount    <- cursor.get[Int]("favourites_count")
      quotesCount        <- count(cursor, "quotes_count")
      favourited         <- flag(cursor, "favourited")
      reblogged          <- flag(cursor, "reblogged")
      bookmarked         <- flag(cursor, "bookmarked")
      muted              <- flag(cursor, "muted")
      pinned             <- flag(cursor, "pinned")
      editedAt           <- cursor.get[Option[Instant]]("edited_at")
      language           <- cursor.get[Option[String]]("language").map(_.filter(_.nonEmpty))
      text               <- cursor.get[Option[String]]("text").map(_.filter(_.nonEmpty))
      card               <- cursor.get[Option[PreviewCard]]("card")
      quote              <- cursor.get[Option[Quote]]("quote")
      poll               <- cursor.get[Option[Poll]]("poll")
      mediaAttachments   <- cursor.get[Option[List[MediaAttachment]]]("media_attachments").map(_.getOrElse(Nil))
    yield Status(
      id = id,
      uri = uri,
      url = url,
      account = account,
      content = content,
      createdAt = createdAt,
      visibility = visibility,
      inReplyToId = inReplyToId,
      inReplyToAccountId = inReplyToAccountId,
      spoilerText = spoilerText,
      sensitive = sensitive,
      reblog = reblog,
      repliesCount = repliesCount,
      reblogsCount = reblogsCount,
      favouritesCount = favouritesCount,
      quotesCount = quotesCount,
      favourited = favourited,
      reblogged = reblogged,
      bookmarked = bookmarked,
      muted = muted,
      pinned = pinned,
      editedAt = editedAt,
      language = language,
      text = text,
      card = card,
      quote = quote,
      poll = poll,
      mediaAttachments = mediaAttachments
    )
  }

  given Decoder[QuoteState] =
    Decoder.decodeString.emap(value => QuoteState.fromWire(value).toRight(s"Unknown quote state '$value'"))

  given Decoder[QuoteApprovalPolicy] = Decoder.decodeString.emap(value =>
    QuoteApprovalPolicy.fromWire(value).toRight(s"Unknown quote approval policy '$value'")
  )

  given Decoder[PreviewCardType] =
    Decoder.decodeString.emap(value => PreviewCardType.fromWire(value).toRight(s"Unknown preview card type '$value'"))

  given Decoder[PreviewCard] = Decoder.instance { cursor =>
    for
      url                <- cursor.get[String]("url")
      title              <- cursor.get[String]("title")
      description        <- cursor.get[Option[String]]("description").map(_.getOrElse(""))
      cardType           <- cursor.get[PreviewCardType]("type")
      authorName         <- cursor.get[Option[String]]("author_name").map(_.getOrElse(""))
      authorUrl          <- cursor.get[Option[String]]("author_url").map(_.getOrElse(""))
      providerName       <- cursor.get[Option[String]]("provider_name").map(_.getOrElse(""))
      providerUrl        <- cursor.get[Option[String]]("provider_url").map(_.getOrElse(""))
      html               <- cursor.get[Option[String]]("html").map(_.getOrElse(""))
      width              <- count(cursor, "width")
      height             <- count(cursor, "height")
      image              <- cursor.get[Option[String]]("image").map(_.filter(_.nonEmpty))
      embedUrl           <- cursor.get[Option[String]]("embed_url").map(_.getOrElse(""))
      blurhash           <- cursor.get[Option[String]]("blurhash").map(_.filter(_.nonEmpty))
      missingAttribution <- flag(cursor, "missing_attribution")
    yield PreviewCard(
      url = url,
      title = title,
      description = description,
      cardType = cardType,
      authorName = authorName,
      authorUrl = authorUrl,
      providerName = providerName,
      providerUrl = providerUrl,
      html = html,
      width = width,
      height = height,
      image = image,
      embedUrl = embedUrl,
      blurhash = blurhash,
      missingAttribution = missingAttribution
    )
  }

  /** `quoted_status` embeds a `Status`, and `Status.quote` embeds a `Quote`; both decoders are `lazy` so the cycle is
    * broken while each stays a single shared instance.
    */
  given Decoder[Quote] = quote

  private lazy val quote: Decoder[Quote] = Decoder.instance { cursor =>
    for
      state          <- cursor.get[QuoteState]("state")
      quotedStatus   <- cursor.get[Option[Status]]("quoted_status")
      quotedStatusId <- cursor.get[Option[Id]]("quoted_status_id")
    yield Quote(state, quotedStatus, quotedStatusId)
  }

  given Decoder[ShallowQuote] = Decoder.instance { cursor =>
    for
      state          <- cursor.get[QuoteState]("state")
      quotedStatusId <- cursor.get[Option[Id]]("quoted_status_id")
    yield ShallowQuote(state, quotedStatusId)
  }

  given Decoder[Context] = Decoder.instance { cursor =>
    for
      ancestors   <- cursor.get[List[Status]]("ancestors")
      descendants <- cursor.get[List[Status]]("descendants")
    yield Context(ancestors, descendants)
  }

  given Decoder[ScheduledStatusPoll] = Decoder.instance { cursor =>
    for
      options    <- cursor.get[List[String]]("options")
      expiresIn  <- cursor.get[Int]("expires_in")
      multiple   <- flag(cursor, "multiple")
      hideTotals <- flag(cursor, "hide_totals")
    yield ScheduledStatusPoll(options, expiresIn, multiple, hideTotals)
  }

  given Decoder[ScheduledStatusParams] = Decoder.instance { cursor =>
    for
      text           <- cursor.get[Option[String]]("text").map(_.getOrElse(""))
      mediaIds       <- cursor.get[Option[List[Id]]]("media_ids")
      sensitive      <- cursor.get[Option[Boolean]]("sensitive")
      spoilerText    <- cursor.get[Option[String]]("spoiler_text").map(_.filter(_.nonEmpty))
      visibility     <- cursor.get[Option[Visibility]]("visibility")
      language       <- cursor.get[Option[String]]("language").map(_.filter(_.nonEmpty))
      scheduledAt    <- cursor.get[Option[Instant]]("scheduled_at")
      poll           <- cursor.get[Option[ScheduledStatusPoll]]("poll")
      idempotency    <- cursor.get[Option[String]]("idempotency")
      inReplyToId    <- cursor.get[Option[Id]]("in_reply_to_id")
      quotedStatusId <- cursor.get[Option[Id]]("quoted_status_id")
      policy         <- cursor.get[Option[QuoteApprovalPolicy]]("quote_approval_policy")
    yield ScheduledStatusParams(
      text = text,
      mediaIds = mediaIds,
      sensitive = sensitive,
      spoilerText = spoilerText,
      visibility = visibility,
      language = language,
      scheduledAt = scheduledAt,
      poll = poll,
      idempotency = idempotency,
      inReplyToId = inReplyToId,
      quotedStatusId = quotedStatusId,
      quoteApprovalPolicy = policy
    )
  }

  given Decoder[ScheduledStatus] = Decoder.instance { cursor =>
    for
      id          <- cursor.get[Id]("id")
      scheduledAt <- cursor.get[Instant]("scheduled_at")
      params      <- cursor.get[ScheduledStatusParams]("params")
      media       <- cursor.get[Option[List[MediaAttachment]]]("media_attachments").map(_.getOrElse(Nil))
    yield ScheduledStatus(id, scheduledAt, params, media)
  }

  /** `POST /api/v1/statuses` returns a `ScheduledStatus` exactly when `scheduled_at` is present. */
  given Decoder[StatusPostResult] = Decoder.instance { cursor =>
    val scheduled =
      cursor.value.asObject.exists(_.apply("scheduled_at").exists(json => !json.isNull))
    if scheduled then cursor.as[ScheduledStatus].map(StatusPostResult.Scheduled.apply)
    else cursor.as[Status].map(StatusPostResult.Posted.apply)
  }
