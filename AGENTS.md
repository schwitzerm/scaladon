# scaladon — project knowledge base

**Generated:** 2026-12-12 · **Commit:** `fe8a1e2` · **Branch:** `dev/v0.4.0/modular-core`
**Maintained:** the decision log below is authoritative and hand-maintained; the rest regenerates with `/init-deep`.

## OVERVIEW
A Mastodon 5.0 / API v12 client for Scala 3, split into five sbt projects. Cats and http4s are
adapters on top of a pure core; no HTTP library or effect leaks into the domain.

## STRUCTURE
```
scaladon/
├── core/       values, errors, neutral transport values (no third-party compile dep)
├── circe/      every JSON instance + Endpoint/Request/Response
├── cats/       Mastodon[F], 25 algebras, EndpointRunner, HttpBackend, translation, instances
├── http4s/     ember interpreter + MastodonHttp4s.resource (only project naming http4s)
├── project/    BuildGuard enforces the module closure
├── README.md   human overview, module table, usage
└── .plan/      local-only plan/epic method (git-excluded; its AGENTS.md wins inside)
```

## WHERE TO LOOK
| Task | Location | Notes |
|---|---|---|
| Public client | `cats/.../Mastodon.scala` | `Mastodon[F]`, `live`, `anonymous`, `mapK` |
| Add/change an endpoint | `cats/.../api/<Namespace>.scala` | trait + endpoints + private `Live*` |
| Endpoint → request | `cats/.../api/EndpointRunner.scala` | auth, URL, error classification |
| Typed recovery | `cats/.../api/package.scala` | `attemptApi` |
| Transport contract | `cats/.../http/HttpBackend.scala` | `run` + `mapK` |
| Interpreter | `http4s/.../http4s/` | ember backend, Resource constructors |
| JSON instances | `circe/.../codec/Codecs.scala` | ordering-sensitive |
| Domain + errors | `core/.../domain/` | `ApiError`, `Id`, `Status` |
| Build law | `build.sbt`, `project/BuildGuard.scala` | forbidden deps per module |
| Tests | `<module>/src/test/scala/…` | 46 suites / 434 tests (last verified 2026-11-28) |

## CODE MAP
| Symbol | Kind | Location | Refs |
|---|---|---|---|
| `Id` | opaque `String` | `core/.../domain/Id.scala` | 470 |
| `ApiError`/`ApiException` | enum + exception | `core/.../domain/ApiError.scala` | 57 / 23 |
| `Status` | case class | `core/.../domain/Status.scala` | 91 |
| `Endpoint[A]` | case class + constructors | `circe/.../api/Endpoint.scala` | 240 |
| `Request`/`Response` | case classes | `circe/.../http/` | — |
| `HttpBackend[F]` | trait | `cats/.../http/HttpBackend.scala` | 24 |
| `EndpointRunner[F]` | case class | `cats/.../api/EndpointRunner.scala` | 61 |
| `Mastodon[F]` | case class (25 fields) | `cats/.../Mastodon.scala` | 87 |

(Refs are `grep -rnw` counts over main sources, for orientation only.)

## CONVENTIONS
Deviations from stack defaults; the module files carry the rest.
- **Effects only at the boundary.** `HttpBackend.run` is the only effectful member; domain, codecs
  and endpoint construction are total.
- **`MonadThrow` is the ceiling** for `EndpointRunner`, `Mastodon` and every `mapK`. `Async`
  (plus fs2 `Network`) exists only in `http4s`.
- **One error channel:** methods return `F[A]` and raise `ApiException(ApiError)`; `attemptApi`
  gives values at edges. Cancellation is never wrapped.
- **Endpoints are data** interpreted by the runner; bodies omit absent options, never `null`.
- **Codec ordering is load-bearing:** primitives before derived, recursive decoders `lazy`.
- **Scala 3 only:** significant indentation, enums, opaque types, `given`/`using`; `Id` not `ID`;
  plural algebra traits; `Live*` private; `*Endpoint` constructors.
- **Tests:** munit; live in the module of their subject; no network, sleeps or wall clock; a test
  must fail when the behaviour it names regresses.

## ANTI-PATTERNS
- Never add Cats/circe/http4s/fs2/log4cats to `core`, nor http4s/fs2/log4cats to `cats`; `BuildGuard` fails.
- Never restore the 0.3.2 tree or reintroduce `EitherT` into public results.
- Never catch `CancellationException`; never fold it into `ApiError`.
- Never put JSON in the domain, effects in core, or `org.http4s` outside `http4s/`.
- Never pin a shared multipart boundary; part content types with CR/LF/NUL must be rejected.
- Never emit absent request fields as JSON `null`; never default an unknown wire enum.
- Never add a namespace directly to `Mastodon` without field + constructors + `mapK`.
- No opportunistic endpoints, dependencies or abstractions while porting.
- Do not "fix" `.idea/`; do not reformat outside the source tree.

## UNIQUE STYLES
- **Split packages are deliberate:** `ca.schwitzer.scaladon.http` spans core/circe/cats and `.api`
  spans circe/cats. Module identity is the artifact, not the package.
- **Translation is natural:** every wrapper exposes `mapK[G: MonadThrow](F ~> G)`; `Future` is
  named only in `cats/.../translation/FutureTranslation.scala`.
- **Optional-token endpoints are not expressible:** `Endpoint.authenticated` is a boolean.
- **`Statuses.post` returns `StatusPostResult`** (`Posted`/`Scheduled`), not `Status`.
- **`Request.toString` is the safe rendering**, not the storage; reflecting over `headers` bypasses it.

## COMMANDS
```bash
sbt -batch projects
sbt -batch compile
sbt -batch test
sbt -batch core/test
sbt -batch "core/dependencyGuard; cats/dependencyGuard"
sbt -batch "testOnly ca.schwitzer.scaladon.api.StatusesSuite"
sbt -batch cats/console
```
JDK 27.0.1 works; sbt 2.1.1 is pinned. The build is warning-free — keep it that way.

## DECISIONS
- **2026-11-26 — Stack:** Scala 3.10.1, Cats 2.13, Cats Effect 3.7.1; artifact `0.4.0-SNAPSHOT`; JDK 27 verified.
- **2026-11-26 — Pure FP:** total core, effects only at `HttpBackend`, expected failures typed in `F`.
- **2026-11-26 — Typeclasses + categories:** `Decoder[A]`, `HttpBackend[F]`, `F[_]`, `~>`.
- **2026-11-26 — Cats as translation layer:** `mapK` both ways; `FutureTranslation` (`IO.fromFuture`, `Dispatcher`).
- **2026-11-26 — JSON circe:** one `Codecs` object in `circe/`; core stays JSON-free.
- **2026-11-26 — HTTP http4s 0.23.39 + ember:** pure CE3 backend; `Resource`-managed construction.
- **2026-11-26 — `Async` at the interpreter only:** widening core would break `Future` translation.
- **2026-11-26 — Domain corrections:** `Id` opaque string, RFC 3339 `Instant`, total `Visibility.fromWire`, omit nulls, redacted `BearerToken`.
- **2026-11-27 — Target API v12 (Mastodon 5.0), latest only.** Deliberate breaks: `StatusPostResult`,
  boolean auth flag, form bodies, `runWithResponse`.
- **2026-11-27 — Errors:** one channel `ApiException(ApiError)`, no `EitherT`; `MonadThrow` everywhere.
- **2026-11-27 — Closeout wave:** full namespace surface (Media, Polls, Filters, Push, …); PR #20.
- **2026-11-28 — Toolchain refresh:** sbt 2.1.1, Scala 3.10.1, CE 3.7.1, circe 0.14.17, http4s 0.23.39.
- **2026-11-28 — 0.3.2 removed:** no old source root, dependency or copied file; history only.
- **2026-11-28 — Modular split (M-01…M-09):** five projects + `BuildGuard`; instances now import as
  `ca.schwitzer.scaladon.instances.given`.
- **2026-11-28 — Hardening (H-01…H-06):** `Request.toString` redaction, `Status.mediaAttachments`,
  fresh multipart boundary + CR/LF/NUL rejection, `Endpoint.putForm`; `HardeningRegressionSuite` guards them.
Full history and rationale: git history of this file; newer decisions append here with a date.

## OPEN QUESTIONS
Deferred to the maintainer; do not guess in code.
- `createApp`/`login` and the `~/.scaladon` disk cache: in the library at all, and where tokens live?
- Namespaces as a record of algebras vs one typeclass.
- Release/versioning policy and package-compatibility promises.
- A retry/backoff helper (hand-rolled or `cats-retry`) driven by `ApiError.retryable`/`Retry-After`.

## NOTES
- `Mastodon` is `Mastodon[F[_]]`; there is no eager global client. Build one with `Mastodon.live`,
  `Mastodon.anonymous` or `MastodonHttp4s.resource`.
- `mapK` needs the target effect's `MonadThrow` at the call site; a `~>` alone is not enough.
- `_config.yml` publishes `README.md` as the GitHub Pages site — keep it presentable.
- `codecs` initialization order matters; `MediaType`/`MediaAttachment` must stay above `status`.
- `Status.mediaAttachments` is decoded, not inferred: `Nil` means the server omitted the key.
