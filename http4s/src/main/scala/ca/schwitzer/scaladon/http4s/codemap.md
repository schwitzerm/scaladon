# http4s/src/main/scala/ca/schwitzer/scaladon/http4s/

## Responsibility

The `ca.schwitzer.scaladon.http4s` package: two objects and two files. `Http4sBackend` is the http4s interpreter of the
`HttpBackend` algebra — it translates the transport-neutral `Request` into an http4s `Request` (aliased `Http4sRequest`),
runs it through a `Client[F]`, and projects the `Http4sResponse` back into the algebra's `Response`. `MastodonHttp4s`
adds the ergonomic constructors that wire that interpreter to the core `Mastodon` client. This is the only package in
the project permitted to reference http4s.

## Design

`object Http4sBackend` (in `Http4sBackend.scala`) exposes three public entry points:

- `fromClient[F[_]: Async](client: Client[F]): HttpBackend[F]` — the adapter proper. It builds the algebra value with
  `HttpBackend.of[F] { request => ... }`, so any http4s `Client` (ember, blaze, a stub) can back the client. Its doc
  comment makes the intent explicit: the concrete library is confined here.
- `resource[F[_]: Async: Network]: Resource[F, HttpBackend[F]]` — an ember client owned as a `Resource`
  (`EmberClientBuilder.default[F].build.map(fromClient[F])`), so the connection pool is released deterministically.
- Nothing else is public; `toHttp4sRequest`, `readBody`, `encodeMultipart`, `multipartMediaType`, `freshBoundary`,
  `hasForbiddenHeaderCharacter`, `quoted` and `toMethod` are `private`.

Type requirements are deliberately local to this layer: `Async` (ember drives connection management and streams
responses) and fs2's `Network` are needed only for the interpreter, never for the algebras, which stay weak enough for
`mapK` translation to effects such as `Future`.

Request construction (`toHttp4sRequest`) is pure — it returns `Either[Throwable, Http4sRequest[F]]`. Headers become
`Header.Raw(CIString(name), value)`; the payload is chosen by precedence `body` (JSON, `json.noSpaces` +
`application/json`) → `multipart` → `form` (`UrlForm(fields*)`) → none.

Multipart is encoded by hand into an `Array[Byte]` using a `ByteArrayOutputStream`, one `Content-Disposition: form-data`
part at a time, with a boundary regenerated for every encoding (a fixed boundary would let crafted upload bytes collide
with the framing). Part content types containing CR, LF or NUL are rejected with an `IllegalArgumentException`, and
`quoted` escapes backslashes/quotes and strips CR/LF from header parameters.

Response decoding (`readBody`) is deliberately minimal: drain the body with `bodyText.compile.string`, lower-case
header names with `Locale.ROOT`, and return `Response(HttpStatus(response.status.code), body, headers)`. No status
mapping or exception throwing occurs here.

`object MastodonHttp4s` (`MastodonHttp4s.scala`) is a facade: `resource[F[_]: Async: Network](host: Host, token:
BearerToken): Resource[F, Mastodon[F]] = Http4sBackend.resource[F].map(backend => Mastodon.live(backend, host,
token))`. The core `Mastodon` type remains http4s-free; this is the single import a user needs for the bundled transport.

## Flow

A single call, `HttpBackend.run(request)`:

1. `toHttp4sRequest(request).liftTo[F]` — a bad URL or bad multipart part content type surfaces as a failed `F`
   (`IllegalArgumentException`) instead of an exception thrown in pure code.
2. `toMethod` maps `HttpMethod.GET/POST/PUT/PATCH/DELETE` onto http4s `Method`, and `Uri.fromString(request.url)`
   supplies the absolute target.
3. `client.run(http4sRequest)` yields a `Resource[F, Http4sResponse[F]]` for one exchange; `.use(readBody[F])` drains
   and converts it, then releases the exchange (ember returns the connection to the pool).
4. The resulting `Response` is returned unchanged in `F`.

Lifecycle: a caller uses `Http4sBackend.resource` or `MastodonHttp4s.resource` in a `Resource` scope. Acquiring runs
`EmberClientBuilder.default.build`, creating the ember `Client` and its pool; `fromClient` (directly, or inside
`Mastodon.live`) wraps it; on scope release the pool is shut down. Every `run` in between borrows from that shared pool
and must not outlive the scope.

## Integration

- Upstream: `ca.schwitzer.scaladon.http` from `scaladon-cats` — `HttpBackend` (with `HttpBackend.of`), `HttpMethod`,
  `Multipart`; `Request`/`Response`/`HttpStatus` arrive from `scaladon-circe`/`scaladon-core` through `scaladon-cats`.
  `Mastodon`, `Host` and `BearerToken` come from `scaladon-cats` as well (`Mastodon.live(backend, host, token)`).
- Third-party: `org.http4s.client.Client` and `org.http4s.ember.client.EmberClientBuilder`, `org.typelevel.ci.CIString`,
  `cats.effect.{Async, Resource}`, `cats.syntax.*` and `fs2.io.net.Network`.
- Downstream: callers obtain the interpreter through `Http4sBackend.resource` or the one-call `MastodonHttp4s.resource`;
  the root aggregate project depends on this module so the published `scaladon` artifact carries the bundled transport.
- Build constraints: `scaladon-http4s` is the only sbt project that may name http4s (enforced by `BuildGuard` in the
  other projects), and it declares `http4s-ember-client`, `cats-effect` and `fs2-io` as its compile dependencies.
