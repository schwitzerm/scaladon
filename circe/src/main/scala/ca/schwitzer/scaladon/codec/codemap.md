# circe/src/main/scala/ca/schwitzer/scaladon/codec/

## Responsibility

The circe typeclass instances for every `ca.schwitzer.scaladon.domain` type, so the domain module depends on no
JSON library. There are 85 `Decoder`s (the whole Mastodon REST surface as modelled by `core`) and three `Encoder`s
(`Id`, `Visibility`, `Instant`). It is decode-heavy by design; outbound request bodies are assembled as `Json` by
the caller.

The instances are no longer one object. They are split into one `trait` per API area, all mixed into
`object Codecs`, so consumers still write `import ca.schwitzer.scaladon.codec.Codecs.given` and demand
`Decoder[A]`.

## Structure

```
codec/
├── DecoderSupport.scala              private[codec] object — pure helpers (not instances)
├── PrimitiveCodecs.scala             Id / Visibility / Instant (both directions)
├── MediaCodecs.scala                 MediaType, MediaAttachment
├── AccountCodecs.scala               Account, AccountField, AccountRole, AccountSource, AccountState*, CredentialAccount,
│                                     Relationship, ProfileField, Profile
├── SharedEntityCodecs.scala          ShallowTag, TagHistory, Tag, PollOption, Poll
├── StatusCodecs.scala                Status, Quote*, PreviewCard*, Context, ScheduledStatus*, StatusPostResult
├── CollectionNotificationCodecs.scala  CollectionItem*, Collection*, Notification*
├── NotificationV2Codecs.scala        NotificationGroup, GroupedNotifications, UnreadCount
├── OAuthCodecs.scala                 OAuthToken, OAuthServerMetadata, UserInfo
├── DiscoveryCodecs.scala             SearchResults
├── AsyncRefreshCodecs.scala          AsyncRefreshState, AsyncRefreshStatus
├── ReportListCodecs.scala            ReportCategory, RepliesPolicy, Report, MastodonList
├── FilterMarkerCodecs.scala          Filter*, Marker*, Map[MarkerTimeline, Marker]
├── AnnouncementTrendCodecs.scala     CustomEmoji, Announcement*, TrendLink
├── SuggestionPushCodecs.scala        Suggestion*, Push*
├── InstanceCodecs.scala              TimelineAccess, FeedAccess, InstanceUrls, *Configuration, Registrations, Instance
└── Codecs.scala                      object — mixes every trait above
```

## Design

- **One `trait` per API area; `extends` is the dependency graph.** A trait that owns a decoder needing another
  area's given extends that area's trait (`StatusCodecs extends MediaCodecs with AccountCodecs with
  SharedEntityCodecs`). Sibling mixins of `Codecs` are *not* in scope inside a trait body, so a missing or
  dropped edge is a **compile error**, not a runtime surprise. `object Codecs` mixes them all; inherited givens
  are object members, so `import Codecs.given` keeps working.
- **Ordering within a trait:** eager/non-deferred captures (`Decoder.forProductN`, non-lazy `val`s) require the
  referenced given to be declared above them in the *same* trait (`status` before `Context`/`StatusPostResult` in
  `StatusCodecs`). `Decoder.instance` bodies and `private lazy val` decoders defer implicit lookup until decode
  time, which is how `accountDecoder` (`AccountCodecs`) and `status`/`quote` (`StatusCodecs`) safely handle
  recursion and forward references to givens declared later in the same trait. Cross-trait dependencies are
  `extends` edges, so no declaration order is needed there.
- **`PrimitiveCodecs`** holds the three primitive instances with both directions (`Id` as a JSON string,
  `Visibility` via its `wire`, `Instant` as RFC 3339). Traits that decode `Id`, `Visibility`, or `Instant` extend
  it (directly or transitively); traits that only use plain primitives or `DecoderSupport` helpers (`OAuthCodecs`,
  `AsyncRefreshCodecs`, `InstanceCodecs`) do not.
- **`DecoderSupport`** holds pure helpers that are *called*, not searched: `flag`, `count`, `parseTimestamp`,
  `requiredTimestamp`, `optionalTimestamp`, `fieldDecoder`, the non-given `intLike`/`tokenCreatedAt`, and the
  generic `optionalEntity[A]`. Being plain functions, they add no inheritance edge.
- **Sum types go through the smart constructors.** Enum-like domain types decode with
  `Decoder.decodeString.emap(value => X.fromWire(value).toRight(s"Unknown ..."))`, so unknown wire values fail
  loudly: `Visibility`, `MediaType`, `TimelineAccess`, `AccountStateError`, `QuoteState`, `QuoteApprovalPolicy`,
  `PreviewCardType`, `CollectionItemState`, `AsyncRefreshState`, `ReportCategory`, `RepliesPolicy`, `FilterContext`,
  `FilterAction`, `MarkerTimeline`, `SuggestionSource`, `PushPolicy`.
- **Recursive decoders are `private lazy val`s** within their trait: `accountDecoder` (`moved` embeds an
  `Account`), `status` (`reblog` embeds a `Status`), `quote` (`quoted_status` embeds a `Status` while
  `Status.quote` embeds a `Quote`). The public givens are thin aliases.
- **Tolerance helpers encode policy, not ad-hoc code:** empty-string optionals → `None` (`.filter(_.nonEmpty)`);
  nullable arrays → `Nil` (`.getOrElse(Nil)`); absent booleans → `false`; absent ints → `0`; three timestamp
  shapes accepted by `parseTimestamp`; `intLike` accepts an integer or a numeric string; `tokenCreatedAt` accepts
  UNIX seconds or RFC 3339 because `OAuthToken.created_at` is the one non-RFC 3339 timestamp.
- **Two hand-written composite decoders:** `Decoder[StatusPostResult]` sniffs `scheduled_at` and branches to
  `.Scheduled`/`.Posted`; `Decoder[Map[MarkerTimeline, Marker]]` validates each hash key through
  `MarkerTimeline.fromWire` so an unknown timeline fails rather than being dropped.
- **Encoders are minimal:** only `Id`, `Visibility` and `Instant`. No entity has an `Encoder`.

## Flow

Decode: `Response.json` (or any `Json`) → `Decoder.instance`/`Decoder.forProductN` → field-by-field
`cursor.get[T](key)` for-comprehension → `Either[DecodingFailure, A]` → mapped to `ApiError.Decode` by
`Endpoint.decodeWith`. Decoders never see HTTP status or headers; they only see a `Json`.

Encode: an `Id`, `Visibility` or `Instant` converted to `JsonString` via the three instances, then composed by
the caller with `Json.obj` into a request body. Nothing here encodes a whole `Account`/`Status`.

## Integration

- Depends on `io.circe.*` and `cats.syntax.traverse.*` (the only cats usage: `Option[Json].traverse(...)`), and on
  `ca.schwitzer.scaladon.domain.*` from `core`.
- Consumed by `Endpoint`'s `decodeWith` (via `Decoder[A]` context bounds) and therefore by every endpoint
  definition in `scaladon-cats`; `scaladon-cats` and `scaladon-http4s` never restate a codec.
- Tested per API area by `circe/src/test/scala/ca/schwitzer/scaladon/codec/*CodecsSuite.scala`, which pin the
  tolerance decisions above.
