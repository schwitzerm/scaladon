# cats/

## Responsibility

`scaladon-cats` is the effect layer of the client: it turns the pure descriptions in `scaladon-core` and the JSON
boundary in `scaladon-circe` into an effect-polymorphic, tagless-final Mastodon API client. Everything in this project is
parameterised by an effect `F[_]`; nothing here performs I/O, and nothing names a concrete HTTP library. The one seam
where the network enters is the `HttpBackend[F]` typeclass, which the separately published `scaladon-http4s` module
interprets.

The result is a client that can be run on `IO`, on a test stub, or translated between effects without touching requests
or responses.

## Design

Three layers, each a small abstraction:

1. **Algebras (tagless-final).** Each API section is a `trait` such as `Statuses[F[_]]`, `Accounts[F[_]]`,
   `Timelines[F[_]]` with one method per endpoint, returning `F[...]` (see `api/codemap.md`).
2. **Interpreter.** `EndpointRunner[F: MonadThrow]` compiles an `Endpoint[A]` value into a `Request`, runs it through
   the backend, and decodes the `Response` into `A` (see `api/codemap.md`). `Endpoint` itself is data — method, path,
   query, body/form/multipart, an `authenticated` flag and a `Json => Either[ApiError, A]` decoder.
3. **Transport typeclass.** `HttpBackend[F]` is a single method `run(request: Request): F[Response]`, with `mapK` and
   `apply`/`of`/`const` constructors (see `http/codemap.md`).

`Mastodon[F]` is a `final case class` whose fields are the 25 namespace algebras — a case class of algebras, not a trait
with methods. That shape makes the client a plain value: immutable, shareable, and translatable field-by-field via
`mapK[G](transform: F ~> G): Mastodon[G]`, a natural transformation applied to each namespace. The constructors are
`Mastodon.live(backend, host, token)` and `Mastodon.anonymous(backend, host)`, both delegating to the private
`fromRunner`, which calls each namespace's `live(runner)`.

The effect ceiling is `MonadThrow` — deliberately not `Async`. `MonadThrow` supplies `raiseError`/`handleErrorWith` and is
all the runner needs to model typed failures. The error channel carries `ApiException(ApiError)`, where `ApiError` is the
structured enum from core (`Transport`, `Http`, `RateLimited`, `Decode`, `NotAuthenticated`); `api.attemptApi` recovers
only that exception into `Either[ApiError, A]`. Keeping the bound weak is what lets `mapK` work for any pair of effects
and lets the low-level HTTP interpreter choose a stronger constraint (`Async`) privately.

`instances.scala` holds the Cats instances for core values (`Eq`/`Order`/`Show` for `Id`, `Show` for the wire-backed
enums, `HttpStatus` and a redacting `Show[BearerToken]`), placed here because a companion must live beside its type and
core must stay free of Cats.

## Flow

A call such as `client.statuses.fetch(id)`:

`Mastodon[F]` field (`Statuses[F]`, a `LiveStatuses` instance) → builds an `Endpoint[Status]` via the companion endpoint
constructor → `EndpointRunner.run` → `build` assembles the absolute URL from `Host.baseUrl`, path and encoded query and
attaches `Authorization: Bearer <token>` only when `endpoint.authenticated` → `HttpBackend.run(request)` →
`Response` → `interpret` maps non-success statuses to `ApiError` and decodes success bodies with the endpoint's decoder
→ `F[A]`, with failures raised as `ApiException`.

`mapK` flow: a natural transformation `F ~> G` is passed to `Mastodon.mapK`, which forwards it to every namespace's
`mapK`; each rebuilds its `Live*` class around `runner.mapK(transform)`, and `EndpointRunner.mapK` rebuilds itself around
`backend.mapK(transform)`. Request construction, decoding and error mapping are untouched — only the effect changes.

## Integration

- **Depends on** `scaladon-core` (`compile->compile`) for domain values, `Request`/`Response` peers and `ApiError`, and
  on `scaladon-circe` (`compile->compile`) for `Endpoint`, `Request`, `Response` and the codecs.
- **Third-party:** `cats-core`, `cats-effect`, `circe-core`. `cats-effect` is used only by `translation` (`IO`,
  `Dispatcher`).
- **Must not depend on** http4s, fs2 or log4cats; `build.sbt` enforces this with `BuildGuard.settings(Seq("http4s-",
  "fs2-", "log4cats-"))`.
- **Consumed by** `scaladon-http4s` (which supplies `HttpBackend[F]` and calls `Mastodon.live`) and by the root
  `scaladon` aggregate, which depends on this project for the published compatibility surface.

Sub-maps:

- [src/main/scala/ca/schwitzer/scaladon/codemap.md](src/main/scala/ca/schwitzer/scaladon/codemap.md) — the client value
  (`Mastodon`) and Cats instances.
- [src/main/scala/ca/schwitzer/scaladon/api/codemap.md](src/main/scala/ca/schwitzer/scaladon/api/codemap.md) — the
  namespace algebras, `Endpoint`, `EndpointRunner`, `attemptApi`.
- [src/main/scala/ca/schwitzer/scaladon/http/codemap.md](src/main/scala/ca/schwitzer/scaladon/http/codemap.md) — the
  `HttpBackend` transport typeclass.
- [src/main/scala/ca/schwitzer/scaladon/translation/codemap.md](src/main/scala/ca/schwitzer/scaladon/translation/codemap.md)
  — `Future`/`IO` translation.
