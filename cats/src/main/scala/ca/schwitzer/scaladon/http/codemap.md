# cats/src/main/scala/ca/schwitzer/scaladon/http/

## Responsibility

Defines `HttpBackend[F]` — the single seam between pure, effect-polymorphic code and the network. Everything above this
trait is total; an interpreter (Akka, http4s, sttp, a test stub) supplies `F` and performs the actual I/O. This package
contains no transport implementation and no HTTP library reference.

## Design

`trait HttpBackend[F[_]]` has exactly one abstract member:

```scala
def run(request: Request): F[Response]
```

`Request` and `Response` are the data types from `scaladon-circe` (`ca.schwitzer.scaladon.http`): `Request` carries an
absolute `url`, `method`, `headers`, and at most one of `body: Option[Json]`, `form: Option[List[(String, String)]]` or
`multipart: Option[Multipart]`; `Response` carries `status: HttpStatus`, the raw `body: String` and case-insensitive
lookup via `header(name)`, with `json: Either[ApiError, Json]` for parsing. Decoding into domain types is not the
backend's job — it belongs to `Endpoint`.

Structural members of the trait:

- `mapK[G[_]](transform: F ~> G): HttpBackend[G]` — a natural transformation between effect categories, implemented as
  `new HttpBackend[G] { def run(r) = transform(self.run(r)) }`. It changes `F` to `G` without touching requests,
  responses, or the client that uses them; this is the mechanism the whole design relies on (see
  `translation/FutureTranslation`).
- `object HttpBackend` constructors: `apply[F](using backend: HttpBackend[F])` (summon an implicit backend),
  `of[F](f: Request => F[Response])` (a SAM-style factory), and `const[F: Applicative](response: Response)`, which
  answers every request with the same response for tests and documentation.

The trait is intentionally not `Async`-bound: `run` may be implemented with streaming, pooling or a plain `Future`, and
the pure layers only need `Applicative`/`MonadThrow`.

## Flow

Outbound: `EndpointRunner.build` produces a `Request` (URL assembled from `Host.baseUrl` + path + encoded query, bearer
header attached only for authenticated endpoints) → `HttpBackend.run(request)` → `F[Response]`.

Inbound: `Response` returns to `EndpointRunner.interpret`, which maps the status to `ApiError` (`RateLimited` from
`Retry-After` on 429, `Http` otherwise) or runs the endpoint's decoder on the body. Transport-level failures surface as
thrown errors inside `F` and are re-labelled `ApiError.Transport` by `EndpointRunner` (`CancellationException` is
excepted).

Effect swapping: `backend.mapK(fToG)` yields an `HttpBackend[G]`; `EndpointRunner.mapK` uses it, and `Mastodon.mapK`
reaches it through the namespaces, so a client's transport can be translated end-to-end.

## Integration

- Depends on `cats-core` (`~>`, `Applicative`) and the `Request`/`Response` value types owned by `scaladon-circe`; no
  third-party HTTP library is named here, by design and by `BuildGuard` in `build.sbt`.
- Interpreted by `scaladon-http4s` (`Http4sBackend.fromClient` / `Http4sBackend.resource`), and by
  `translation.FutureTranslation.futureBackendToIO` / `ioBackendToFuture` for `Future`-based transports.
- Consumed directly by `EndpointRunner`, which is the only caller in this module.
- Parent map: [../codemap.md](../codemap.md); the runner: [../api/codemap.md](../api/codemap.md).
