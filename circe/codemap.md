# circe/

## Responsibility

`scaladon-circe` is the project's only circe boundary. It holds three things:

- `codec/` — every circe `Decoder`/`Encoder` instance for the `ca.schwitzer.scaladon.domain` types (85 `Decoder`s, 3 `Encoder`s), split into per-area traits + `DecoderSupport` and mixed into `object Codecs` so the domain module stays free of any JSON dependency.
- `api/Endpoint.scala` — `Endpoint[A]`, an API call expressed as an inert case-class value (method, path, query, body, auth flag, decoder) plus its smart constructors.
- `http/Request.scala` and `http/Response.scala` — the two circe-typed wire values exchanged with a transport backend.

Nothing here performs effects, names http4s, or constructs URLs; the package builds the data, the downstream effect layer interprets it.

## Design

Three packages chosen by dependency direction, not by feature:

| Package | Depends on | Content |
| --- | --- | --- |
| `codec` | circe, cats-core | typeclass-given codecs for domain types |
| `api` | `codec`-adjacent circe `Json`, `core` `ApiError`/`HttpMethod`/`Multipart` | request descriptions |
| `http` | circe, `core` `HttpStatus`/`ApiError` | transport values |

Key decisions:

- **Codecs are typeclass instances, not methods on model classes.** Callers demand `Decoder[A]`; instances are split into per-area traits mixed into `object Codecs`, and brought in by `import Codecs.given`.
- **`Endpoint[A]` is data**, an initial algebra of "a request plus how to decode its result"; `EndpointRunner` (in `scaladon-cats`) is one interpreter. The same value can be printed, inspected, or run against a stub.
- **`Request`/`Response` are dumb wire values** with no decoding policy: `Response` only parses the body to `Json`, and header lookup is case-insensitive through an accessor rather than a normalized map.
- **Secrets never reach logs by default:** `Request.toString` redacts credential headers/form fields and reduces payloads to presence markers.

Sub-maps:

- [api/](src/main/scala/ca/schwitzer/scaladon/api/codemap.md) — `Endpoint[A]` and its constructors
- [codec/](src/main/scala/ca/schwitzer/scaladon/codec/codemap.md) — the per-area codec traits, `DecoderSupport`, and the `Codecs` aggregate
- [http/](src/main/scala/ca/schwitzer/scaladon/http/codemap.md) — `Request`/`Response` wire values

## Flow

Two directions run through the module.

Inbound (decode): the backend hands back a `Response(status, body, headers)`; `Response.json` parses the body with `io.circe.parser` into `Either[ApiError, Json]`, mapping a parse failure to `ApiError.Decode`. The text is then fed to `Endpoint.decode: Json => Either[ApiError, A]`, which was baked in at construction time by `Endpoint.decodeWith` and wraps circe's `Decoder` failure as `ApiError.Decode(failure.message)`. No effect type appears anywhere in that path.

Outbound (encode): callers assemble a body as `Json` (the cats layer builds these with `Json.obj`) and pass it to `Endpoint.post`/`patch`, or pass `List[(String, String)]` to the form constructors, or `List[MultipartPart]` to `Endpoint.multipart`. The three `Encoder`s (`Id`, `Visibility`, `Instant`) supply the primitive-to-JSON building blocks; outbound bodies are not produced by deriving an encoder for whole entities.

Request lifecycle: an endpoint value is created in `scaladon-cats`' API algebras, `EndpointRunner.build` turns it into a `Request` (prepending `host.baseUrl`, appending `queryString(endpoint.query)` and adding the `Authorization` header when `authenticated`), `HttpBackend.run` consumes the `Request`, and `EndpointRunner.interpret` maps the returned `Response` back through `endpoint.decode`. `Endpoint` itself never touches the network.

## Integration

- Depends on `core` (`% "compile->compile"`) for `ApiError`, `HttpStatus`, `HttpMethod`, `Host`, `BearerToken`, `Multipart`/`MultipartPart` and every `domain` type, and on `io.circe:circe-core`, `io.circe:circe-parser`, `org.typelevel:cats-core` (`cats.syntax.traverse` is the only cats use).
- Consumed by `scaladon-cats`, which owns `EndpointRunner[F]`, `Request` construction, the `Endpoint` definitions in `ca.schwitzer.scaladon.api.*`, and the effect layer; `scaladon-http4s` reaches these types transitively.
- Because the codecs live here rather than in `domain`, `core` compiles with no circe on the classpath; the reverse leak (http4s types in this module) does not exist either.
