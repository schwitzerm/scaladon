package ca.schwitzer.scaladon.codec

/** JSON codecs for the domain types.
  *
  * Codecs live here, not in the domain companions, so `domain` stays free of any JSON or HTTP dependency. They are
  * typeclass instances: anything that needs to decode `A` takes `Decoder[A]`.
  *
  * Wire conventions: snake_case keys, ids as JSON strings, timestamps as RFC 3339 `Instant`.
  *
  * The instances are assembled by mixing the per-area traits below; consumers import `Codecs.given`. Each trait owns
  * one API area's instances and extends the traits whose instances its decoders need, so a missing dependency is a
  * compile error rather than a declaration-order surprise. Pure helpers (not instances) live in `DecoderSupport`.
  */
object Codecs
    extends PrimitiveCodecs
    with MediaCodecs
    with AccountCodecs
    with SharedEntityCodecs
    with StatusCodecs
    with CollectionNotificationCodecs
    with NotificationV2Codecs
    with OAuthCodecs
    with DiscoveryCodecs
    with AsyncRefreshCodecs
    with ReportListCodecs
    with FilterMarkerCodecs
    with AnnouncementTrendCodecs
    with SuggestionPushCodecs
    with InstanceCodecs
