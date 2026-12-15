# core/

## Responsibility

`scaladon-core` is the dependency-free value layer of the client. It defines what a Mastodon response *is* —
accounts, statuses, filters, instance configuration, errors — and nothing about how it is fetched, encoded or
effected. Every other module speaks in these types.

The package has exactly two sub-packages, each with its own map:

- [`domain/`](src/main/scala/ca/schwitzer/scaladon/domain/codemap.md) — the Mastodon domain ADT, the `Id` newtype
  and the `ApiError` model.
- [`http/`](src/main/scala/ca/schwitzer/scaladon/http/codemap.md) — neutral transport values (`HttpMethod`, `Host`,
  `BearerToken`, `Multipart`).

The module declares no third-party compile dependency: `build.sbt` adds only `munit`, `munit-scalacheck` and
`scalacheck` under `% Test`, and `project/BuildGuard.scala` fails the compile task if any jar prefixed
`cats-`, `circe-`, `http4s-`, `fs2-`, `log4cats-` or `munit-cats-effect` reaches either the compile or the test
classpath. The only imports used by `main` sources are JDK/standard-library ones (`java.time.Instant`,
`java.nio.charset.StandardCharsets`, `scala.concurrent.duration.FiniteDuration`,
`scala.util.control.NoStackTrace`).

## Design

The module is a set of pure data declarations in three recurring shapes:

| Shape | Example | Rule |
| --- | --- | --- |
| `enum` with a `wire: String` member | `Visibility`, `FilterAction`, `PushPolicy`, `QuoteState` | closed wire vocabulary, serialised as the exact API string |
| companion `fromWire(String): Option[T]` | `Visibility.fromWire`, `MediaType.fromWire` | total inverse of `wire`; unknown values decode to `None` — a decode failure, never a silent default |
| `final case class` | `Account`, `Status`, `Instance` | immutable DTO with `Option` for wire-nullable fields and defaults for "omit-means-false" booleans |

Zero-cost newtypes (`opaque type`) carry the two values whose naive type would be dangerous: `Id` (a decimal string
that overflows `Int`) in `domain/`, `BearerToken` in `http/`. No smart constructor validates them — construction is
total (`Id.apply`, `BearerToken.apply`) and the extension `.value` unwraps.

There is no algebra, no typeclass, no `F[_]`, no `IO`, no parser and no encoder in this module. Failure is modelled
as data (`ApiError`) and raised only by consumers, via `ApiException`.

## Flow

Data flows *through* the module, not inside it: values are constructed by decoders in `scaladon-circe`, stored in
`cats` request/response plumbing, and handed back to the caller. Nothing here performs I/O, allocates effects or
holds mutable state.

Consequences of being a leaf:

- Adding a field to a domain type is a compile-time breaking change for the decoder modules only; `core` never
  imports back, so there are no cycles.
- The `wire` strings and `fromWire` inverses are the single contract between the JSON layer and the typed API; a
  newer server value surfaces as `ApiError.Decode` rather than as a stray `String` in caller code.
- `ApiException` is the only `Throwable` the client raises by design (it extends `RuntimeException` with
  `NoStackTrace` and wraps the pure `ApiError`), so every expected failure travels on the effect's error channel.

## Integration

Downstream only. Nothing in the repository depends on `core` *except* the three adapter modules, and `core` depends
on nothing:

| Consumer | How it uses `core` |
| --- | --- |
| `scaladon-circe` | defines the `Encoder`/`Decoder` instances for every `domain` type; its `api.Endpoint` and `http.Request`/`http.Response` carry `HttpMethod`, `Multipart`, `HttpStatus` and produce `ApiError.Decode` |
| `scaladon-cats` | `Mastodon`/`EndpointRunner` take `Host` and `BearerToken`; failures are raised as `ApiException(ApiError)` and recovered by `attemptApi`; `instances.scala` supplies `Show[BearerToken]` that redacts the secret |
| `scaladon-http4s` | `MastodonHttp4s.resource(host: Host, token: BearerToken)` is the entry point; the interpreter translates the neutral transport values into http4s requests |

`scaladon-http4s` depends on `core` transitively through `scaladon-cats` (see `build.sbt`), which is why the leaf
stays free of any library the adapters need.
