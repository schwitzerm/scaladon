# scaladon

## Responsibility

`scaladon` is a Mastodon API client for Scala 3 (Mastodon 5.0 / API v12), built as an effect-polymorphic,
tagless-final library. The repository is a five-project sbt build whose **dependency graph is the architecture**:
a dependency-free value core, a JSON boundary, an effect layer, and a single transport interpreter, tied together
by a compatibility aggregate.

The root project (`.`) has **no sources of its own**. It is two things at once: the sbt build aggregator, and the
published `ca.schwitzer:scaladon` compatibility artifact that `dependsOn(cats, http4s)` so existing users keep one
coordinate. This file is the entry point for the rest of the maps; it also documents the root-level assets.

## Design

The build is layered so that each concern has exactly one owner and no layer reaches back:

```
scaladon-core  ──►  scaladon-circe  ──►  scaladon-cats  ──►  scaladon-http4s
values/errors        JSON + wire values    effect layer       ember interpreter
      │                                                                ▲
      └────────────────────  scaladon (root aggregate)  ───────────────┘
```

| Layer | Owns | May not name |
| --- | --- | --- |
| `core` | domain values, errors, neutral transport values | any third-party library |
| `circe` | every circe codec, `Endpoint`, `Request`/`Response` | http4s, fs2 |
| `cats` | `F[_]` algebras, `Mastodon`, `EndpointRunner`, `HttpBackend` | http4s, fs2, log4cats |
| `http4s` | the ember interpreter + bundled client | — (the only layer allowed to name http4s) |

The two "may not" rules are enforced at compile time by `project/BuildGuard.scala` (which inspects the resolved
classpath for forbidden jar prefixes), not by convention.

Root-level assets:

| Asset | Role |
| --- | --- |
| `build.sbt` | defines the five projects, their `dependsOn` edges, and the per-project `BuildGuard` closure |
| `project/BuildGuard.scala` | the build law: fails compilation if a forbidden dependency reaches `core` or `cats` |
| `project/build.properties` | pins sbt 2.1.1 |
| `.scalafmt.conf` | formatter configuration |
| `README.md` | human-facing overview, module table and usage |
| `.gitignore` | also excludes the local-only codemap tooling (`.slim/`, `codemap.md`) |

## Flow

A request traverses every layer in order, and no layer is skipped:

`Mastodon[F]` namespace method (`cats`) → builds an `Endpoint[A]` value (`circe`) → `EndpointRunner` assembles a
`Request` and attaches auth → `HttpBackend.run` hands the `Request` to the transport → the http4s interpreter
performs the ember exchange and returns a `Response` (`circe` value) → `EndpointRunner` maps the status to an
`ApiError` and decodes the body via the endpoint's `Json => Either[ApiError, A]` decoder → `F[A]`, with expected
failures raised as `ApiException(ApiError)` (a `core` type).

The reverse direction is `mapK`: a natural transformation `F ~> G` is forwarded through `Mastodon` to every
namespace and to the backend, so the same request/decoding pipeline runs on a different effect (or on `Future`,
via `translation`) without any layer above the seam changing.

## Integration

- **Internal edges** (from `build.sbt`): `circe → core`; `cats → core, circe`; `http4s → cats`; root `→ cats, http4s`.
- **Package names span modules**: `ca.schwitzer.scaladon.http` exists in `core`, `circe` and `cats`, and `.api` in
  `circe` and `cats`. The package name is the user contract; the artifact is the dependency boundary. There is no
  `module-info` and no JPMS claim.
- **`project/` is deliberately out of scope for these maps** — it is build tooling, not library code.
- **The map is local-only**: `.slim/` and `codemap.md` are gitignored, and no `AGENTS.md` references them, so a
  reader must open this file explicitly.

## Directory Map

| Directory | Responsibility | Map |
| --- | --- | --- |
| `core/` | Dependency-free value layer: what a Mastodon response *is* | [View](core/codemap.md) |
| `core/…/domain/` | Domain entity `case class`es, closed wire enums, `Id`, `ApiError`/`ApiException` | [View](core/src/main/scala/ca/schwitzer/scaladon/domain/codemap.md) |
| `core/…/http/` | Neutral transport vocabulary: `HttpMethod`, `Host`, `BearerToken`, `Multipart` | [View](core/src/main/scala/ca/schwitzer/scaladon/http/codemap.md) |
| `circe/` | The project's only circe boundary: codecs, `Endpoint`, `Request`/`Response` | [View](circe/codemap.md) |
| `circe/…/api/` | `Endpoint[A]` — one API call as inert data, plus its smart constructors | [View](circe/src/main/scala/ca/schwitzer/scaladon/api/codemap.md) |
| `circe/…/codec/` | All circe `Decoder`/`Encoder` instances for the domain types | [View](circe/src/main/scala/ca/schwitzer/scaladon/codec/codemap.md) |
| `circe/…/http/` | `Request`/`Response` wire values, with redaction and body parsing | [View](circe/src/main/scala/ca/schwitzer/scaladon/http/codemap.md) |
| `cats/` | Effect layer: tagless-final client over `F[_]`, no concrete HTTP library | [View](cats/codemap.md) |
| `cats/…/scaladon/` | The `Mastodon[F]` client value and the Cats instances for core types | [View](cats/src/main/scala/ca/schwitzer/scaladon/codemap.md) |
| `cats/…/api/` | One algebra per API namespace, plus `EndpointRunner` and `attemptApi` | [View](cats/src/main/scala/ca/schwitzer/scaladon/api/codemap.md) |
| `cats/…/http/` | `HttpBackend[F]` — the single seam between pure code and the network | [View](cats/src/main/scala/ca/schwitzer/scaladon/http/codemap.md) |
| `cats/…/translation/` | Bridge between a `Future`-based transport and effect-polymorphic code | [View](cats/src/main/scala/ca/schwitzer/scaladon/translation/codemap.md) |
| `http4s/` | Transport module: the ember interpreter and the bundled client | [View](http4s/codemap.md) |
| `http4s/…/http4s/` | `Http4sBackend` interpreter and `MastodonHttp4s` resource constructors | [View](http4s/src/main/scala/ca/schwitzer/scaladon/http4s/codemap.md) |
