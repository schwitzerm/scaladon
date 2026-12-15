# AGENTS.md — scaladon-circe

## OVERVIEW

The circe boundary: every JSON instance, plus the circe-typed wire values `Endpoint`, `Request` and `Response`.
Allowed deps: `core`, circe-core, circe-parser, cats-core. Forbidden: http4s, fs2, log4cats.

Architecture: [`codemap.md`](codemap.md).

## STRUCTURE

```
circe/src/main/scala/ca/schwitzer/scaladon/
├── codec/                    one trait per API area + DecoderSupport + Codecs aggregate
├── api/Endpoint.scala        endpoint-as-data constructors
└── http/Request.scala, Response.scala
```

Sub-maps: [`api/`](src/main/scala/ca/schwitzer/scaladon/api/codemap.md),
[`codec/`](src/main/scala/ca/schwitzer/scaladon/codec/codemap.md),
[`http/`](src/main/scala/ca/schwitzer/scaladon/http/codemap.md).

## WHERE TO LOOK

| Task | Location | Notes |
|---|---|---|
| Add a JSON instance | `codec/<Area>Codecs.scala` | one `trait` per API area; `extends` the traits whose givens it needs |
| Shared primitives / helpers | `codec/PrimitiveCodecs.scala`, `codec/DecoderSupport.scala` | primitives are instances; helpers are plain calls |
| Build an endpoint | `api/Endpoint.scala` | get/post/patch, `*Form`, `*Multipart`, unit |
| Credential redaction | `http/Request.scala` | `toString` redacts headers + form keys |
| Headers / body | `http/Response.scala` | lower-cased header map; `json` |

## CONVENTIONS

- **Codec structure:** instances live in one `trait` per API area (`AccountCodecs`, `StatusCodecs`, …);
  `PrimitiveCodecs` holds `Id`/`Visibility`/`Instant`; `DecoderSupport` holds non-instance helpers; `object Codecs`
  mixes every trait so `import Codecs.given` still resolves. A decoder's need for another area's given is an
  `extends` edge, checked by the compiler.
- **Ordering matters only *within* a trait:** a given must be declared above any decoder in the *same* trait that
  captures it (e.g. `status` before `Context`/`StatusPostResult`). Cross-trait dependencies are `extends` edges,
  so no declaration order is needed there. Recursive decoders stay `private lazy val`.
- Wire shape: snake_case keys, ids as JSON strings, RFC 3339 `Instant`, empty `spoiler_text`/`url` → `None`,
  absent booleans → `false`, tri-state flags stay `Option`.
- Endpoints are data: explicit path string, `Json.fromFields`, optional fields appended only when present —
  **never** `null`; `authenticated = false` for public endpoints.
- Form bodies via `postForm`/`patchForm`/`putForm`; `putForm` is the one form-PUT constructor.
- Repeated form keys for arrays (`context[]`); `keywords_attributes[][]` order is load-bearing.

## ANTI-PATTERNS

- Express a givens dependency as an `extends` edge, not declaration order; within a trait, never declare a decoder
  above the given it captures.
- Never parse JSON outside the `codec/` traits and the `Response` body helper.
- Never emit absent request fields as `null`.
- Never pin a literal multipart boundary in a test; assert declaration/framing agreement.

## COMMANDS

```bash
sbt -batch circe/test
sbt -batch "testOnly ca.schwitzer.scaladon.codec.PrimitiveCodecsSuite"
```

## VERIFY

- `sbt -batch circe/test` passes; every codec change is covered by a decode or encode test.
