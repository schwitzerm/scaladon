# cats/src/main/scala/ca/schwitzer/scaladon/api/

## Responsibility

The Mastodon REST surface modelled as one algebra per API namespace, plus the interpreter that runs those descriptions
against an `HttpBackend`. This is where "what the API is" (values and endpoint shapes) and "how a call is executed"
(`EndpointRunner`) live — separated, so endpoints can be inspected, printed, or run against a stub.

## Design

**Algebra per namespace.** Each file declares `trait Xxx[F[_]]` with one method per endpoint, every method returning
`F[...]`; each trait ends with `def mapK[G[_]: MonadThrow](transform: F ~> G): Xxx[G]`. The companion holds:

- `def live[F[_]](runner: EndpointRunner[F]): Xxx[F] = new LiveXxx[F](runner)`,
- one **endpoint constructor** per method, e.g. `def fetchEndpoint(id: Id): Endpoint[Status]`, which builds the
  `Endpoint[A]` value and is independently testable,
- a `private final class LiveXxx[F[_]](runner: EndpointRunner[F]) extends Xxx[F]` whose methods are one-liners
  `runner.run(Xxx.fooEndpoint(...))`, and whose `mapK` is `new LiveXxx[G](runner.mapK(transform))`.

`Endpoint[A]` (declared in `scaladon-circe`, in this same package name) is an initial algebra of request descriptions:
`method`, `path`, `query`, `body`, `authenticated`, `decode: Json => Either[ApiError, A]`, plus optional `form` and
`multipart`. Constructors: `Endpoint.get`, `post`, `patch`, `postForm`, `putForm`, `patchForm`, `unit`, `unitForm`,
`multipart`; instance helpers: `withQuery`, `copy`. Nothing in `Endpoint` performs effects.

The 25 namespaces (in `Mastodon` field order): `Statuses`, `Instances`, `Accounts`, `Profile`, `Timelines`,
`Collections`, `Notifications`, `OAuth`, `Media`, `ScheduledStatuses`, `AsyncRefreshes`, `Polls`, `Search`, `Favourites`,
`Blocks`, `Mutes`, `FollowRequests`, `Reports`, `Lists`, `Filters`, `Markers`, `Announcements`, `Trends`, `Suggestions`,
`Push`.

**Interpreter.** `EndpointRunner[F[_]: MonadThrow](backend: HttpBackend[F], host: Host, token: Option[BearerToken])` is
a `final case class` with a cached `private val effect: MonadThrow[F]`. Public operations:

- `run[A](endpoint: Endpoint[A]): F[A]` — `runWithResponse` discarding the raw response.
- `runWithResponse[A](endpoint): F[(A, Response)]` — the escape hatch for endpoints whose meaning is partly in headers
  (`Statuses.context` reads `Mastodon-Async-Refresh`).
- `mapK[G: MonadThrow](F ~> G): EndpointRunner[G]` — rebuilds with `backend.mapK(transform)`, same `host` and `token`.
- `EndpointRunner.anonymous(backend, host)` — `token = None`.

`EndpointRunner` is careful about the shape of failure:

- an authenticated endpoint with no token raises `ApiException(ApiError.NotAuthenticated(endpoint.path))` before touching
  the backend;
- transport failures are wrapped as `ApiError.Transport(cause)` via `effect.adaptError`, but `CancellationException` is
  rethrown untouched — cancellation is not an API error;
- success bodies that are blank are treated as `Json.obj()` so `Endpoint.unit` endpoints succeed, while a typed decoder
  still yields `ApiError.Decode`;
- `429` becomes `ApiError.RateLimited(retryAfter, message)` with `Retry-After` parsed as seconds; any other non-success
  becomes `ApiError.Http(status, detail, body)` with `detail` taken from Mastodon's `{"error": …}`.

The effect bound is `MonadThrow` throughout — never `Async`. That is what allows any effect with an error channel and
makes `mapK` total.

**Typed recovery, one place.** `api/package.scala` is a `package object api` defining an extension
`def attemptApi(using F: MonadThrow[F]): F[Either[ApiError, A]]` on `F[A]`. It maps to `Right`, and in
`handleErrorWith` converts only `ApiException(error)` to `Left(error)` while re-raising everything else — unlike
`.attempt`, defects and cancellation stay in the effect.

**Endpoint-shape decisions worth knowing** (all visible in endpoint constructors): public endpoints pass
`authenticated = false` so no token leaks onto requests that do not need one (`Accounts.fetch`/`statuses`/`followers`/
`following`, `Statuses.fetch`/`context`/`favouritedBy`/`rebloggedBy`, `OAuth.metadata`/`token`/`revoke`,
`Instances.v2`, …); optional query/form fields are flattened from `Option` and omitted when absent, never sent as
`null`/empty (`Accounts.param`, `pageQuery`); repeated keys use `id[]`/`languages[]`; `Statuses.post` returns
`StatusPostResult` because `scheduledAt` makes the server answer `ScheduledStatus`; `Statuses.context` adds the parsed
async-refresh header; `OAuth` also offers pure helpers (`authorizeUrl`, `codeChallengeS256`); `Announcements` and
`AsyncRefreshes` percent-encode a single path segment, turning form-style `+` into `%20`.

## Flow

Request lifecycle for `runner.run(endpoint)`:

1. `runWithResponse` checks `endpoint.authenticated && token.isEmpty` → raise `NotAuthenticated`.
2. `build(endpoint)` assembles `s"${host.baseUrl}${endpoint.path}${queryString(endpoint.query)}"`, with query keys and
   values `URLEncoder`-encoded as UTF-8, and wraps method/body/form/multipart in a `Request`. If authenticated, the
   token is attached as `Authorization: Bearer <token.value>` via `withHeader`.
3. `backend.run(request): F[Response]`, with `adaptError` converting non-cancellation failures to `ApiError.Transport`.
4. `interpret(endpoint, response)`: on success, parse the body (or `{}` when blank) and apply `endpoint.decode`; on
   failure, `httpError(response)` (`RateLimited` for 429, otherwise `Http`).
5. `Left(error)` → `raiseError(ApiException(error))`; `Right(result)` → `pure((result, response))`.

`mapK` flow: `Xxx.mapK` → `LiveXxx` rebuilt over `runner.mapK` → `EndpointRunner.mapK` → `backend.mapK`. URLs are not
rebuilt, since `build` runs per request against the carried `host`.

## Integration

- Depends on `cats-core` (`~>`, `MonadThrow`) and `circe-core` (`Json`, `Decoder`) only; `Endpoint`, `Request`,
  `Response`, `HttpMethod`, `Multipart` and the `Codecs.given` instances come from `scaladon-circe`.
- Sits on `ca.schwitzer.scaladon.http.HttpBackend` as its only transport dependency — no http4s/fs2/log4cats here.
- Consumed by `Mastodon.fromRunner`, which instantiates all 25 `live` algebras; `attemptApi` is the documented user-facing
  recovery combinator for the errors this package raises.
- Parent map: [../codemap.md](../codemap.md); transport: [../http/codemap.md](../http/codemap.md).
