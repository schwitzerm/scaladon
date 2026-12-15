# AGENTS.md — scaladon-http4s

## OVERVIEW

The bundled interpreter and the only project that names http4s. It turns a `Request` into an http4s/ember call
and a response back into a `Response`. Depends on `scaladon-cats`.

Architecture: [`codemap.md`](codemap.md).

## STRUCTURE

```
http4s/src/main/scala/ca/schwitzer/scaladon/http4s/
├── Http4sBackend.scala     HttpBackend[F] interpreter; fromClient / resource
└── MastodonHttp4s.scala    Resource[F, Mastodon[F]] constructors
```

Package map: [`http4s/`](src/main/scala/ca/schwitzer/scaladon/http4s/codemap.md).

## WHERE TO LOOK

| Task | Location | Notes |
|---|---|---|
| Wire a client | `MastodonHttp4s.scala` | `resource[F: Async: Network](host, token)` |
| Reuse a client | `Http4sBackend.scala` | `fromClient[F: Async](Client[F])` |
| Method/body mapping | `Http4sBackend.scala` | JSON body, form, multipart |
| Multipart rules | `Http4sBackend.scala` | fresh boundary; CR/LF/NUL rejected |

## CONVENTIONS

- `Async[F]` **and** fs2 `Network[F]` are required by ember; `IO` has both implicitly.
- Multipart gets a fresh boundary per encoding, used by declaration and framing alike.
- A part content type containing CR, LF or NUL fails before the client runs.
- Keep `http4sVersion` and `fs2Version` moving together in `build.sbt`.
- The runner owns status→`ApiError` mapping; the backend only performs the call.

## ANTI-PATTERNS

- `org.http4s` imports must not appear in `core`, `circe` or `cats`.
- Do not move `HttpBackend` here; it is Cats-typed and lives in `cats/`.
- Never pin or share a multipart boundary in a test or transport.
- Do not swallow transport failures: let them reach the runner as `ApiError.Transport`.

## COMMANDS

```bash
sbt -batch http4s/test
sbt -batch "testOnly ca.schwitzer.scaladon.HardeningRegressionSuite"
```

## VERIFY

- `sbt -batch http4s/test` passes, including `HardeningRegressionSuite` and `Http4sBackendSuite`.
