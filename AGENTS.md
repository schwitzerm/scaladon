# AGENTS.md — scaladon

Persistent guidance for agents working in this repository. Architecture lives in [`codemap.md`](codemap.md);
this file holds the rules, commands and verification gates. Where the two disagree on structure, the codemap wins.

## OVERVIEW

A Mastodon API client for Scala 3, split into five sbt projects. The dependency graph is the architecture: a
dependency-free value core, a circe boundary, an effect layer and one transport interpreter, tied together by a
compatibility aggregate. Effects stay at the edge; the domain is total.

## MODULE LAW

| Project | Directory | May depend on | Must never name |
|---|---|---|---|
| `scaladon-core` | `core/` | Scala library only | cats, circe, http4s, fs2, log4cats, munit-cats-effect |
| `scaladon-circe` | `circe/` | core, circe, cats-core | http4s, fs2, log4cats |
| `scaladon-cats` | `cats/` | core, circe, cats-core, cats-effect | http4s, fs2, log4cats |
| `scaladon-http4s` | `http4s/` | cats, http4s, cats-effect, fs2-io | — (the only project allowed to name http4s) |
| `scaladon` | `.` | cats, http4s | — (aggregate, no sources of its own) |

`project/BuildGuard.scala` enforces the first two rows against the resolved compile **and** test classpath: a
forbidden jar fails `sbt compile`. The law is the build, not a convention.

## REPOSITORY MAP

A hierarchical codemap is committed: [`codemap.md`](codemap.md) is the root atlas, and every module and package
directory has its own `codemap.md`. Read the atlas for architecture, then the map nearest the code you touch.
Module-specific rules live in [`core/AGENTS.md`](core/AGENTS.md), [`circe/AGENTS.md`](circe/AGENTS.md),
[`cats/AGENTS.md`](cats/AGENTS.md) and [`http4s/AGENTS.md`](http4s/AGENTS.md).

## COMMANDS

```bash
sbt -batch projects                 # core, circe, cats, http4s, root
sbt -batch compile                  # runs dependencyGuard for core and cats
sbt -batch test                     # aggregate: all modules
sbt -batch core/test                # one module
sbt -batch "core/dependencyGuard; cats/dependencyGuard"
sbt -batch "testOnly ca.schwitzer.scaladon.api.StatusesSuite"
sbt -batch scalafmtCheckAll         # formatting is enforced by sbt-scalafmt (.scalafmt.conf)
sbt -batch cats/console
```

sbt 2.1.1 and Scala 3.10.1 are pinned in the build; JDK 27 is verified.

## VERIFICATION

Before claiming a change is done:

- `sbt -batch compile` passes, including the `dependencyGuard` tasks.
- `sbt -batch test` passes; new behaviour gets a test that fails when that behaviour regresses.
- `sbt -batch scalafmtCheckAll` passes.
- Tests never touch the network, sleep, or read the wall clock.

## CONVENTIONS

- **Scala 3 only:** significant indentation, enums, opaque types, `given`/`using`; `Id`, not `ID`.
- **Effects only at the edge.** `domain`, `codec` and endpoint construction are total; the only effectful member
  is `HttpBackend.run`.
- **One error channel.** API methods return `F[A]` and raise `ApiException(ApiError)`; `attemptApi` recovers
  typed failures as values.
- **Typeclasses, not inheritance.** `Decoder[A]` for JSON, `HttpBackend[F]` for transport.
- **Endpoints are data.** An `Endpoint[A]` can be inspected, printed, or run against a stub.
- **Translation is natural.** Every wrapper exposes `mapK[G: MonadThrow](F ~> G)`; `Future` is named only in
  `cats/.../translation/FutureTranslation.scala`.
- **Split packages are deliberate.** `ca.schwitzer.scaladon.http` spans core/circe/cats and `.api` spans
  circe/cats; the artifact is the dependency boundary, not the package.
- **Tests** live in the module of their subject; there is no `test->test` dependency.

## ANTI-PATTERNS

- Never add a forbidden dependency to `core` or `cats`; `BuildGuard` fails the build.
- Never put JSON in the domain, effects in `core`, or `org.http4s` outside `http4s/`.
- Never catch or fold `CancellationException` into an `ApiError`.
- Never default an unknown wire enum; a new server value is a decode failure.
- Never emit absent request fields as JSON `null`.
- Never add a namespace to `Mastodon` without its field, constructors and `mapK`.
- Never pin or share a multipart boundary; part content types with CR/LF/NUL are rejected.
- Do not "fix" `.idea/`; do not reformat outside the source tree.

## NOTES

- `Mastodon` is `Mastodon[F[_]]`; there is no eager global client. Build one with `Mastodon.live`,
  `Mastodon.anonymous` or `MastodonHttp4s.resource`.
- `mapK` needs the target effect's `MonadThrow` at the call site; a `~>` alone is not enough.
- `_config.yml` publishes `README.md` as the GitHub Pages site — keep it presentable.
- Codemap change-detection state lives in `.slim/` (git-ignored). After a fresh clone, run the codemap `init`
  once to seed it; `init` skips the committed `codemap.md` files.
- Dated decisions and open questions live in [`docs/decisions.md`](docs/decisions.md).
