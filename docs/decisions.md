# Decisions

Dated decisions and open questions for scaladon. Architecture lives in [`../codemap.md`](../codemap.md); this
file records *why* the shape is what it is. Newer decisions append here with a date.

## Decisions

- **2026-11-26 — Stack:** Scala 3.10.1, Cats 2.13, Cats Effect 3.7.1; artifact `0.4.0-SNAPSHOT`; JDK 27 verified.
- **2026-11-26 — Pure FP:** total core, effects only at `HttpBackend`, expected failures typed in `F`.
- **2026-11-26 — Typeclasses + categories:** `Decoder[A]`, `HttpBackend[F]`, `F[_]`, `~>`.
- **2026-11-26 — Cats as translation layer:** `mapK` both ways; `FutureTranslation` (`IO.fromFuture`, `Dispatcher`).
- **2026-11-26 — JSON circe:** one `Codecs` object in `circe/`; core stays JSON-free.
- **2026-11-26 — HTTP http4s 0.23.39 + ember:** pure CE3 backend; `Resource`-managed construction.
- **2026-11-26 — `Async` at the interpreter only:** widening core would break `Future` translation.
- **2026-11-26 — Domain corrections:** `Id` opaque string, RFC 3339 `Instant`, total `Visibility.fromWire`, omit
  nulls, redacted `BearerToken`.
- **2026-11-27 — Target API v12 (Mastodon 5.0), latest only.** Deliberate breaks: `StatusPostResult`, boolean
  auth flag, form bodies, `runWithResponse`.
- **2026-11-27 — Errors:** one channel `ApiException(ApiError)`, no `EitherT`; `MonadThrow` everywhere.
- **2026-11-27 — Closeout wave:** full namespace surface (Media, Polls, Filters, Push, …).
- **2026-11-28 — Toolchain refresh:** sbt 2.1.1, Scala 3.10.1, CE 3.7.1, circe 0.14.17, http4s 0.23.39.
- **2026-11-28 — 0.3.2 removed:** no old source root, dependency or copied file; history only.
- **2026-11-28 — Modular split:** five projects + `BuildGuard`; instances now import as
  `ca.schwitzer.scaladon.instances.given`.
- **2026-11-28 — Hardening:** `Request.toString` redaction, `Status.mediaAttachments`, fresh multipart boundary
  with CR/LF/NUL rejection, `Endpoint.putForm`; `HardeningRegressionSuite` guards them.

## Open questions

Deferred to the maintainer; do not guess in code.

- `createApp`/`login` and a `~/.scaladon` disk cache: in the library at all, and where do tokens live?
- Namespaces as a record of algebras vs. one typeclass.
- Release/versioning policy and package-compatibility promises.
- A retry/backoff helper (hand-rolled or `cats-retry`) driven by `ApiError.retryable` / `Retry-After`.
