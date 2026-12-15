# http4s/

## Responsibility

`scaladon-http4s` is the transport module: the http4s/ember interpreter of the `HttpBackend` algebra and the bundled,
ready-to-use `Mastodon` client built on top of it. It is the only project in the build whose sources or dependency
declarations name http4s; every layer above it (`core`, `circe`, `cats`) stays transport-agnostic. Two files live here:

- `Http4sBackend.scala` — `object Http4sBackend`: converts the transport-neutral `Request`/`Response` values into
  http4s messages and adapts an http4s `Client[F]` (ember, blaze or a test client) into an `HttpBackend[F]`.
- `MastodonHttp4s.scala` — `object MastodonHttp4s`: one-call constructors that pair the ember-backed interpreter with
  the core `Mastodon` client under a single `Resource`.

## Design

- **Interpreter of an algebra.** `HttpBackend[F]` (in `scaladon-cats`) has the single member `run(Request): F[Response]`.
  `Http4sBackend.fromClient` supplies it via `HttpBackend.of[F]`, so the module introduces no new abstraction — it is
  one of several possible interpreters (a test stub, sttp and Akka are named as alternatives in the algebra's docs).
- **`Resource`-based lifecycle.** `Http4sBackend.resource[F: Async: Network]` returns
  `Resource[F, HttpBackend[F]]` built from `EmberClientBuilder.default[F].build.map(fromClient[F])`. The connection
  pool is therefore acquired when the `Resource` is used and released deterministically when its scope closes; there is
  no manual `close`/`shutdown`.
- **Effect requirements live only here.** The interpreter needs `Async` (ember's connection management and response
  streaming) and an fs2 `Network` instance; the algebras themselves do not, which is what lets `HttpBackend.mapK`
  translate to weaker carriers such as `Future`.
- **Hand-rolled multipart encoding.** http4s is used only for the request/response model; multipart bodies are assembled
  byte-for-byte in `encodeMultipart` with a fresh UUID-based boundary per encoding (`freshBoundary`), a
  `Content-Disposition: form-data` header per part, and rejection of part content types containing CR, LF or NUL.
  Header parameters are escaped by `quoted` to stay on one line.
- **Payload precedence.** `Request` carries at most one of `body`, `form`, `multipart`; `toHttp4sRequest` resolves them
  in that order (JSON via `withEntity(json.noSpaces)` + `application/json`, then multipart, then `UrlForm`, then a bare
  request).
- **No status checking.** `readBody` returns `Response(HttpStatus(response.status.code), body, headers)` for every
  status; interpreting success/failure is the caller's (higher layers') job, not the transport's.

The module map for the package lives at [`src/main/scala/ca/schwitzer/scaladon/http4s/codemap.md`](src/main/scala/ca/schwitzer/scaladon/http4s/codemap.md).

## Flow

1. Higher layers produce a `ca.schwitzer.scaladon.http.Request` (absolute `url`, `HttpMethod`, header `Map`, and one
   optional payload) and call the `HttpBackend` obtained from this module.
2. `fromClient`'s lambda calls `toHttp4sRequest` (pure, `Either[Throwable, Http4sRequest[F]]`), lifting a parse failure
   — e.g. an invalid URL — into `F` with `liftTo[F]`.
3. `toMethod` maps the `HttpMethod` ADT onto http4s `Method` values; headers become `Header.Raw(CIString(name), value)`
   entries in `Headers`.
4. `client.run(http4sRequest).use(readBody[F])` opens one ember request/response exchange; the response body is drained
   with `bodyText.compile.string`, header names are lower-cased (`Locale.ROOT`) into a `Map[String, String]`, and the
   resulting `Response` is returned. Release of the ember exchange happens at `.use`.
5. At the lifecycle level: `Http4sBackend.resource` / `MastodonHttp4s.resource` acquire the ember client (and its pool)
   on scope entry, hand the wrapped `HttpBackend[F]` (or `Mastodon[F]` via `Mastodon.live(backend, host, token)`) to the
   body of the `Resource`, and release the pool on scope exit.

## Integration

- Depends on `scaladon-cats` (`compile->compile`) for `HttpBackend`, `Request`, `Response`, `Multipart`,
  `HttpMethod`, `HttpStatus` (and transitively `core`/`circe`), plus the libraries `org.http4s:http4s-ember-client`,
  `org.typelevel:cats-effect` and `co.fs2:fs2-io`.
- Consumed by the root aggregate `scaladon` project, which `aggregate`s and `dependsOn`s it so the published artifact
  re-exports the bundled transport.
- Tests in `src/test` (`Http4sBackendSuite`, `HardeningRegressionSuite`) exercise the interpreter; the module also
  declares `slf4j-nop` and munit/munit-cats-effect/scalacheck in `Test`.
