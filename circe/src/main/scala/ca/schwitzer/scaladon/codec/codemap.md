# circe/src/main/scala/ca/schwitzer/scaladon/codec/

## Responsibility

`Codecs` is the single object holding the circe typeclass instances for every `ca.schwitzer.scaladon.domain` type, so the domain module depends on no JSON library. It provides 85 `Decoder`s (the whole Mastodon REST surface as modelled by `core`) and three `Encoder`s (`Id`, `Visibility`, `Instant`). It is decode-heavy by design; outbound request bodies are assembled as `Json` by the caller.

## Design

- **Typeclass instances in one object.** Everything is a `given` inside `object Codecs`; consumers import `Codecs.given` (or rely on the companion-less search from an import) and demand `Decoder[A]`.
- **Wire conventions** (from the scaladoc): snake_case keys, ids as JSON strings (`Decoder[Id] = Decoder.decodeString.map(Id.apply)`), timestamps as RFC 3339 `Instant`.
- **Sum types go through the smart constructors.** Enum-like domain types are decoded with `Decoder.decodeString.emap(value => X.fromWire(value).toRight(s"Unknown ..."))`, so unknown wire values fail loudly with a readable message: `Visibility`, `MediaType`, `TimelineAccess`, `AccountStateError`, `QuoteState`, `QuoteApprovalPolicy`, `PreviewCardType`, `CollectionItemState`, `AsyncRefreshState`, `ReportCategory`, `RepliesPolicy`, `FilterContext`, `FilterAction`, `MarkerTimeline`, `SuggestionSource`, `PushPolicy`.
- **Declaration order is load-bearing.** Implicit search inside the object only sees givens declared *above* the point of use. Hence `Decoder[Id]`, `Decoder[Visibility]`, `Decoder[Instant]` and `Decoder[MediaType]` come first — the explicit comment above `Decoder[MediaType]` records that `Status` and `ScheduledStatus` depend on it. Reordering the file can silently change derivation.
- **Recursive decoders are `private lazy val`s.** `accountDecoder` (because `moved` embeds another `Account`), `status` (because `reblog` embeds a `Status`), and `quote` (because `quoted_status` embeds a `Status` while `Status.quote` embeds a `Quote`) are lazy so the cycle is broken and each stays a single shared instance; the public givens (`Decoder[Account]`, `Decoder[Status]`, `Decoder[Quote]`) are thin aliases. `decodeOption` and `optionalAccount` traverse `Option[Json]` with those lazy decoders.
- **Tolerance helpers encode policy, not ad-hoc code:**
  - `flag(cursor, field)` — `Option[Boolean]` defaulting to `false`; `count(cursor, field)` — `Option[Int]` defaulting to `0`.
  - `parseTimestamp` accepts the three shapes Mastodon emits (RFC 3339 `Z`, numeric offset, bare date as midnight UTC); `requiredTimestamp`/`optionalTimestamp` wrap it into `DecodingFailure` with `cursor.history`.
  - `fieldDecoder` factors the shared shape of `AccountField` and `ProfileField` (`name`, `value`, `verified_at`).
  - `intLike` accepts an integer or a numeric string (tag history counts).
  - `tokenCreatedAt` accepts a UNIX-seconds number or an RFC 3339 string, because `OAuthToken.created_at` is the one non-RFC 3339 timestamp in the API.
  - Empty-string optionals are normalized to `None` with `.filter(_.nonEmpty)`; nullable arrays collapse to `Nil` with `.getOrElse(Nil)`.
- **Two hand-written composite decoders** instead of derivation: `Decoder[StatusPostResult]` sniffs `scheduled_at` and branches to `StatusPostResult.Scheduled` / `.Posted`; `Decoder[Map[MarkerTimeline, Marker]]` validates each hash key through `MarkerTimeline.fromWire` so an unknown timeline fails rather than being dropped.
- **Encoders are minimal:** `Encoder[Id]` (string), `Encoder[Visibility]` (`_.wire`), `Encoder[Instant]` (`.toString`). No entity has an `Encoder`.

## Flow

Decode: `Response.json` (or any `Json`) → `Decoder.instance`/`Decoder.forProductN` → field-by-field `cursor.get[T](key)` for comprehension → `Either[DecodingFailure, A]` → mapped to `ApiError.Decode` by `Endpoint.decodeWith`. Decoders never see HTTP status or headers; they only see a `Json`.

Encode: an `Id`, `Visibility` or `Instant` converted to `JsonString` via these three instances, then composed by the caller with `Json.obj` into a request body. Nothing here encodes a whole `Account`/`Status`.

Nested resolution order at runtime follows the declaration blocks, which mirror the API sections: primitives → `Account`/`MediaAttachment`/`Status` → instance → accounts → statuses → collections/notifications → oauth → shared entities → discovery → async refreshes → notifications v2 → reports/lists → filters/markers → announcements/trends → suggestions/push.

## Integration

- Depends on `io.circe.*` and `cats.syntax.traverse.*` (the only cats usage: `Option[Json].traverse(decoder.decodeJson)`), and on `ca.schwitzer.scaladon.domain.*` from `core`.
- Consumed by `Endpoint`'s `decodeWith` (via `Decoder[A]` context bounds in the constructors) and therefore by every endpoint definition in `scaladon-cats`; `scaladon-cats` and `scaladon-http4s` never restate a codec.
- Tested per API section by `circe/src/test/scala/ca/schwitzer/scaladon/codec/*CodecsSuite.scala` (`PrimitiveCodecsSuite`, `AccountsCodecsSuite`, `StatusesCodecsSuite`, `PushCodecsSuite`, …), which pin the tolerance decisions above.
