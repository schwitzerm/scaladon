# AGENTS.md — scaladon-core

## OVERVIEW

Domain values, typed errors and neutral transport values. **No third-party compile dependency** is the law:
cats, circe, http4s, fs2 and log4cats must never resolve here. `project/BuildGuard.scala` checks the resolved
compile **and** test classpaths on every compile.

Architecture: [`codemap.md`](codemap.md).

## STRUCTURE

```
core/src/main/scala/ca/schwitzer/scaladon/
├── domain/   values, ApiError/ApiException, Status, MediaAttachment, …
└── http/     neutral transport values: HttpMethod, Host, BearerToken, Multipart
```

Sub-maps: [`domain/`](src/main/scala/ca/schwitzer/scaladon/domain/codemap.md) and
[`http/`](src/main/scala/ca/schwitzer/scaladon/http/codemap.md).

## WHERE TO LOOK

| Task | Location | Notes |
|---|---|---|
| Expected failures | `domain/ApiError.scala` | `enum ApiError`; `ApiException` is `NoStackTrace` |
| Ids | `domain/Id.scala` | opaque `String`; never an `Int` |
| Wire enums | `domain/Visibility.scala` | `wire` + total `fromWire: Option` |
| Status shapes | `domain/Status.scala`, `StatusPostResult.scala` | recursive `reblog`/`quote` |
| Media | `domain/MediaAttachment.scala` | `MediaType` enum |
| Transport values | `http/` | `BearerToken`'s redacting `Show` instance lives in `cats` |
| Guard | `../project/BuildGuard.scala` | forbidden jar prefixes for this module |

## CONVENTIONS

- Pure, total data: no effects, no JSON, no HTTP client, no `Future`/`IO`.
- `java.time` only as `Instant`; timestamps stay RFC 3339 at the edge.
- Opaque newtypes for sensitive or tricky values (`Id`, `BearerToken`).
- An unknown wire enum is a decode failure, never a silent default.

## ANTI-PATTERNS

- Never import Cats, circe, http4s, fs2 or log4cats — the guard is the build.
- Never put JSON instances here; they belong to `circe/.../codec/Codecs.scala`.
- Never add an effectful method or an `F[_]` type to the domain.
- Do not widen a type with transport concerns; neutral values live in `http/`.

## COMMANDS

```bash
sbt -batch core/test
sbt -batch core/dependencyGuard
```

## VERIFY

- `sbt -batch compile` (which runs `dependencyGuard`) and `sbt -batch core/test` pass.
- Adding a field breaks only the decoder modules at compile time; nothing here imports back.
