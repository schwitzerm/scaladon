# AGENTS.md — scaladon-cats

## OVERVIEW

The effect layer: `Mastodon[F]`, one algebra per API namespace, the endpoint runner, the `HttpBackend`
typeclass, translation and the Cats instances. Depends on `core` + `circe`; declares no http4s, fs2 or log4cats
artifact (`BuildGuard` enforces it).

Architecture: [`codemap.md`](codemap.md).

## STRUCTURE

```
cats/src/main/scala/ca/schwitzer/scaladon/
├── Mastodon.scala            namespace fields; live / anonymous / mapK
├── api/                      the namespace algebras + EndpointRunner.scala + package.attemptApi
├── http/HttpBackend.scala    the transport typeclass
├── translation/FutureTranslation.scala   the only site naming Future
└── instances.scala           Eq/Order/Show givens (package ca.schwitzer.scaladon.instances)
```

Sub-maps: [`scaladon/`](src/main/scala/ca/schwitzer/scaladon/codemap.md),
[`api/`](src/main/scala/ca/schwitzer/scaladon/api/codemap.md),
[`http/`](src/main/scala/ca/schwitzer/scaladon/http/codemap.md),
[`translation/`](src/main/scala/ca/schwitzer/scaladon/translation/codemap.md).

## WHERE TO LOOK

| Task | Location | Notes |
|---|---|---|
| Add an algebra method | `api/<Namespace>.scala` | trait + companion endpoints + private `Live*` |
| Endpoint → Request | `api/EndpointRunner.scala` | auth, URL assembly, error mapping |
| Typed recovery | `api/package.scala` | `attemptApi` catches only `ApiException` |
| Transport contract | `http/HttpBackend.scala` | `run`, `mapK`; stub with `of`/`const` |
| Future bridge | `translation/FutureTranslation.scala` | `IO.fromFuture`, `Dispatcher` |
| Instances | `instances.scala` | users import `…instances.given` |

## CONVENTIONS

- **`MonadThrow` is the ceiling.** `EndpointRunner`, `Mastodon` and every `mapK` take it; algebra methods add
  no constraint. `Async` belongs to the http4s interpreter.
- Algebra shape: `trait <Name>[F[_]]`, a companion with `*Endpoint` values and `def live`, and a
  `private final class Live<Name>`. Methods delegate to `runner.run(...)`.
- One error channel: `F[A]`, raising `ApiException(ApiError)`; `attemptApi` at edges only.
- Add a namespace field to `Mastodon` **and** its `mapK`; never directly to the client.
- Tests live in the module of the type they exercise; there is no `test->test` dependency.

## ANTI-PATTERNS

- Never add an http4s, fs2 or log4cats dependency; the guard fails the build.
- Never widen an algebra or `mapK` to `Async` without a concrete reason and scaladoc.
- Never return `Either`/`EitherT` from an algebra; never fold `CancellationException` into an API error.
- `Future` is named only in `translation/`; nowhere else.
- Never emit absent request fields as JSON `null`.

## COMMANDS

```bash
sbt -batch cats/test
sbt -batch cats/dependencyGuard
sbt -batch cats/console
```

## VERIFY

- `sbt -batch cats/test` passes, including `PublicSurfaceSuite`, which guards the published API shape.
