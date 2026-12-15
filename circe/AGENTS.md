# AGENTS.md — scaladon-circe

## OVERVIEW

The circe boundary: every JSON instance, plus the circe-typed wire values `Endpoint`, `Request` and `Response`.
Allowed deps: `core`, circe-core, circe-parser, cats-core. Forbidden: http4s, fs2, log4cats.

Architecture: [`codemap.md`](codemap.md).

## STRUCTURE

```
circe/src/main/scala/ca/schwitzer/scaladon/
├── codec/Codecs.scala        all givens, ordering-sensitive
├── api/Endpoint.scala        endpoint-as-data constructors
└── http/Request.scala, Response.scala
```

Sub-maps: [`api/`](src/main/scala/ca/schwitzer/scaladon/api/codemap.md),
[`codec/`](src/main/scala/ca/schwitzer/scaladon/codec/codemap.md),
[`http/`](src/main/scala/ca/schwitzer/scaladon/http/codemap.md).

## WHERE TO LOOK

| Task | Location | Notes |
|---|---|---|
| Add a JSON instance | `codec/Codecs.scala` | one `object Codecs`; append in order |
| Build an endpoint | `api/Endpoint.scala` | get/post/patch, `*Form`, `*Multipart`, unit |
| Credential redaction | `http/Request.scala` | `toString` redacts headers + form keys |
| Headers / body | `http/Response.scala` | lower-cased header map; `json` |

## CONVENTIONS

- **Codec ordering is load-bearing:** a given must be declared above every decoder that captures it; primitives
  before derived; recursive decoders are `private lazy val`; `MediaType` and `MediaAttachment` stay above
  `status`. A violation compiles and fails at runtime.
- Wire shape: snake_case keys, ids as JSON strings, RFC 3339 `Instant`, empty `spoiler_text`/`url` → `None`,
  absent booleans → `false`, tri-state flags stay `Option`.
- Endpoints are data: explicit path string, `Json.fromFields`, optional fields appended only when present —
  **never** `null`; `authenticated = false` for public endpoints.
- Form bodies via `postForm`/`patchForm`/`putForm`; `putForm` is the one form-PUT constructor.
- Repeated form keys for arrays (`context[]`); `keywords_attributes[][]` order is load-bearing.

## ANTI-PATTERNS

- Never reorder a given below the decoder that captures it.
- Never parse JSON outside `Codecs` and the `Response` body helper.
- Never emit absent request fields as `null`.
- Never pin a literal multipart boundary in a test; assert declaration/framing agreement.

## COMMANDS

```bash
sbt -batch circe/test
sbt -batch "testOnly ca.schwitzer.scaladon.codec.PrimitiveCodecsSuite"
```

## VERIFY

- `sbt -batch circe/test` passes; every codec change is covered by a decode or encode test.
