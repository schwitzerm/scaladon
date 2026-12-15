# core/src/main/scala/ca/schwitzer/scaladon/domain/

## Responsibility

The Mastodon domain model as pure Scala: the entity `case class`es a client renders, the closed enums that mirror the
API's wire vocabularies, the `Id` value type, and the failure model (`ApiError` / `ApiException`). Nothing here knows
about JSON, HTTP, effects or any third-party library.

## Design

### Value types

All entities are immutable `final case class`es with no methods beyond field access. They group by API surface:

| File | Types |
| --- | --- |
| `Id.scala` | `opaque type Id = String` (+ `Id.apply`, `.value`) |
| `HttpStatus.scala` | `HttpStatus(code: Int)` with `isSuccess`; constants `Ok`, `Created`, `Unauthorized`, `NotFound` |
| `ApiError.scala` | `ApiError` enum, `ApiException` |
| `Visibility.scala` | `Visibility` enum (`Public`, `Unlisted`, `Private`, `Direct`, `Default`) |
| `Account.scala` | `AccountField`, `AccountRole`, `Account` (recursive via `moved`), `AccountSource`, `CredentialAccount` |
| `AccountState.scala` | `AccountStateError` enum, `AccountState` |
| `Profile.scala` | `ProfileField`, `Profile` |
| `Relationship.scala` | `Relationship` |
| `Status.scala` | `Status` (recursive via `reblog`, `quote`) |
| `Context.scala` | `Context`, `AsyncRefresh` (decoded `Mastodon-Async-Refresh` header value) |
| `StatusPostResult.scala` | `enum StatusPostResult { Posted, Scheduled }` |
| `ScheduledStatus.scala` | `ScheduledStatusPoll`, `ScheduledStatusParams`, `ScheduledStatus` |
| `Poll.scala` | `PollOption`, `Poll` |
| `MediaAttachment.scala` | `MediaType` enum, `MediaAttachment` |
| `PreviewCard.scala` | `PreviewCardType` enum, `PreviewCard` |
| `Quote.scala` | `QuoteState` enum, `QuoteApprovalPolicy` enum, `Quote`, `ShallowQuote` |
| `Filter.scala` | `FilterContext` enum, `FilterAction` enum, `FilterKeyword`, `FilterStatus`, `Filter` |
| `Marker.scala` | `MarkerTimeline` enum, `Marker` |
| `MastodonList.scala` | `RepliesPolicy` enum, `MastodonList` |
| `Notification.scala` | `NotificationFallback`, `Notification` |
| `NotificationGroup.scala` | `NotificationGroup`, `GroupedNotifications`, `UnreadCount` |
| `Announcement.scala` | `CustomEmoji`, `AnnouncementMention`, `AnnouncementStatus`, `AnnouncementReaction`, `Announcement` |
| `Collection.scala` | `ShallowTag`, `CollectionItemState` enum, `CollectionItem`, `Collection`, `CollectionWithAccounts` |
| `Tag.scala` / `Trends.scala` | `TagHistory`, `Tag` / `TrendLink` |
| `SearchResults.scala` | `SearchType` enum (request filter), `SearchResults` |
| `Suggestion.scala` | `SuggestionSource` enum, `Suggestion` |
| `Report.scala` | `ReportCategory` enum, `Report` |
| `PushSubscription.scala` | `PushPolicy` enum, `PushAlerts`, `PushAlertSettings`, `PushSubscription` |
| `OAuth.scala` | `OAuthGrantType` enum, `OAuthServerMetadata`, `OAuthToken`, `UserInfo` |
| `Instance.scala` | `TimelineAccess` enum, `FeedAccess`, `TimelinesAccess`, `InstanceUrls`, `VapidConfiguration`, `AccountsConfiguration`, `StatusesConfiguration`, `MediaConfiguration`, `PollsConfiguration`, `TranslationConfiguration`, `CollectionsConfiguration`, `InstanceConfiguration`, `Registrations`, `ApiVersions`, `Instance` |
| `AsyncRefreshStatus.scala` | `AsyncRefreshState` enum, `AsyncRefreshStatus` |

### `Id`

`opaque type Id = String`, zero-cost at runtime, with a total constructor and an extension accessor. The wire ids are
decimal strings that routinely exceed `Int.MaxValue`, so the opaque type makes "id is a number" unrepresentable.

### The `ApiError` model

`enum ApiError` is the exhaustive failure ADT, each case shaped for a distinct caller reaction:

| Case | Payload | Meaning |
| --- | --- | --- |
| `Transport(cause)` | `Throwable` | no HTTP response: DNS, TLS, connection, timeout |
| `Http(status, detail, body)` | `HttpStatus`, `Option[String]`, `String` | any non-success status that is not 429 |
| `RateLimited(retryAfter, detail)` | `Option[FiniteDuration]`, `Option[String]` | HTTP 429, wait parsed from `Retry-After` |
| `Decode(detail)` | `String` | 2xx body that did not decode into the expected type |
| `NotAuthenticated(path)` | `String` | endpoint needs a token and the client has none |

Shared derived behaviour, defined once on the enum: `message` (one human-readable line, falling back from server
`detail` to the raw body), `retryable` (true for `Transport`, `RateLimited`, and `Http` with 5xx or 408),
`isNotFound` / `isUnauthorized` (404 / 401 predicates), and `underlying` (the wrapped `Throwable` for `Transport`).
The companion's `ApiError.fromThrowable` recovers the typed error from an `ApiException` on an error channel and
returns `None` for anything else.

`ApiException(error: ApiError)` extends `RuntimeException(error.message, ...)` with `NoStackTrace`. It is the single
exception type the client raises: the payload stays pure data, so callers can `.attempt` and match instead of
catching. `HttpStatus`, `Visibility` and `Id` live in this package specifically so this ADT can be expressed without
importing a client library.

### The enum convention

Iso-valued enums expose the API string as a constructor field, `wire: String` (e.g. `FilterAction.Warn extends
FilterAction("warn")`), and a companion `fromWire(value: String): Option[T]` that is the total inverse. Most also
expose `all: List[T]` via `values.toList` and implement `fromWire` as `all.find(_.wire == value)`; the small
vocabularies (`MediaType`, `OAuthGrantType`, `TimelineAccess`, `AccountStateError`, `AsyncRefreshState`) match
inline. `SearchType` is the exception: it models a request `type` parameter, so it has `wire` but no `fromWire`.
`AsyncRefreshState` exposes `wire` as a `def` rather than a constructor field.

The invariant is deliberate: an unknown wire value yields `None`, which the codec turns into `ApiError.Decode`.
There is no "unknown" escape hatch except where the server documents one (`MediaType.Unknown`), so a server addition
is noticed rather than silently misrendered.

### Nullable-field conventions

- `Option[T]` where the wire distinguishes absent from present (`Account.discoverable`, `Status.spoilerText`,
  `Poll.votersCount`, `Collection.description`).
- `Option[Boolean]` for viewer-relative or state-dependent flags (`read`, `suspended`, `memorial`), and plain
  `Boolean` with a default for flags that are always expected or default to `false` when absent (`PushAlerts`,
  `Relationship`).
- List fields normalise an absent or `null` array to `Nil` (`Filter.keywords`, `Report.ruleIds`, `Tag.history`,
  `ScheduledStatus.mediaAttachments`), so callers never branch on "missing list".
- Empty strings collapse to `None` where the API uses both `""` and `null` for absence (`Status.spoilerText`,
  `Report.comment`).

### Tri-state request types

`PushAlertSettings` mirrors `PushAlerts` with `Option[Boolean]` per field so "leave unchanged" (`None`) is distinct
from `false`; `PushAlerts` keeps plain booleans because a `PUT` replaces the whole map. The same request/response
asymmetry appears in `ScheduledStatusParams` (every authoring option optional, since the server stores `null`) versus
`Status` (server always fills required fields).

## Flow

The package is inert. Data enters when a decoder in `scaladon-circe` constructs an instance; it leaves as a return
type or field access. Control flow is limited to two places:

1. `ApiError` derivation — `message`, `retryable`, `isNotFound`, `isUnauthorized`, `underlying`, and
   `ApiError.fromThrowable` are total pattern matches over the closed enum.
2. `fromWire` lookup — a total inversion from wire string to enum case, returning `Option`.

No I/O, no effects, no mutable state, no laziness. `ApiException` is the only value that can leave the module on an
error channel, and only because a consumer chose to raise it.

## Integration

Consumed by the three adapters and by nothing else:

- **`scaladon-circe`** owns every `Encoder`/`Decoder` for these types (`codec.Codecs` and the suites). This is where
  the `Option`/`Nil` normalisation and the `fromWire` → `ApiError.Decode` translation live; the domain classes stay
  free of codec concerns.
- **`scaladon-cats`** returns these types from the API algebras (`Status`, `Account`, `GroupedNotifications`,
  `Instance`, …) inside `F[_]`, and raises `ApiException(ApiError)` on failure; `api.attemptApi` converts the
  exception back into `Either[ApiError, A]`. Endpoint code matches on `ApiError.Http(HttpStatus(...))` predicates
  such as `isNotFound`.
- **`scaladon-http4s`** never names a domain type directly; it feeds the interpreter that the `cats` layer drives.

Because `domain` imports only the standard library, the package remains usable in any future transport or effect
stack without dragging one in.
