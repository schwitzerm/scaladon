# core/src/main/scala/ca/schwitzer/scaladon/http/

## Responsibility

The transport vocabulary, expressed without a transport library. Four values describe *what* a request is — verb,
destination, credential and body — so that the `cats` layer can build requests and the `http4s` layer can execute
them without either module owning the types.

## Design

| Type | File | Shape |
| --- | --- | --- |
| `HttpMethod` | `HttpMethod.scala` | `enum` with `name: String`: `GET`, `POST`, `PUT`, `PATCH`, `DELETE` |
| `Host` | `Host.scala` | `final case class Host(value: String)` with `baseUrl: String` |
| `BearerToken` | `BearerToken.scala` | `opaque type BearerToken = String`, plus `apply` and `.value` |
| `Multipart`, `MultipartPart` | `Multipart.scala` | `final case class` body of `List[MultipartPart]`; part = name + optional filename/contentType + raw `Array[Byte]` |

`HttpMethod` is a closed iso-enum: the `name` field is the exact wire verb, but there is no `fromWire` because the
client only ever *emits* verbs — it never parses one.

`Host` is the only type that performs a transformation. `baseUrl` strips a trailing `/` and prepends `https://`
unless the value already starts with `http://` or `https://`, so callers may pass either a bare host
(`Host("code.party")`) or a full origin. It does not validate, normalise case, resolve IDNs or reject paths; the
convention is "bare host in, scheme decided here", and the class is a plain case class rather than a validated smart
constructor.

`BearerToken` is a zero-cost newtype over `String` with a total constructor and an extension accessor. Its purpose is
making accidental use impossible: the token cannot be concatenated into a URL or `toString`-ed as a bare string
without unwrapping, which is what lets `scaladon-cats` supply a redacting `Show[BearerToken]`.

`Multipart` models a `multipart/form-data` body as an ordered list of parts. `MultipartPart` keeps `bytes:
Array[Byte]` and makes `filename`/`contentType` optional, so a text field is a part with neither. Two smart
constructors on the companion remove encoding guesswork:

- `MultipartPart.text(name, value)` — encodes the value as UTF-8.
- `MultipartPart.file(name, filename, contentType, bytes)` — a file field with both attributes set.

The boundary string is deliberately *not* part of `Multipart`: it is a property of the encoding, so the interpreter
chooses it at render time. The part bytes are raw, so no layer below has to guess charset or transfer encoding.

## Flow

Values are constructed by the `cats`/`circe` request builders and consumed by the transport interpreter; the package
itself has no flow, only declarations:

1. `scaladon-circe`'s `api.Endpoint` stores an `HttpMethod` and an optional `Multipart`/form body.
2. `scaladon-cats`' `Mastodon`/`EndpointRunner` hold a `Host` and an `Option[BearerToken]`, decide whether an endpoint
   is authenticated, and hand the neutral request to an `HttpBackend[F]`.
3. `scaladon-http4s` translates `HttpMethod`, `Host.baseUrl`, `BearerToken.value` and the `Multipart` parts into
   http4s `Request`/`Entity` values and picks the multipart boundary.

Nothing in this package throws, performs I/O, or depends on the domain package — the two sub-packages are siblings
with no reference between them.

## Integration

Consumers, all downstream:

- **`scaladon-circe`** — `api.Endpoint` stores `method: HttpMethod` and `multipart: Option[Multipart]`, and its
  companion factories (`get`, `post`, `patch`, `postForm`, `putForm`, `patchForm`, `unit`, `unitForm`, `multipart`)
  name the verb; `http.Request` carries `HttpMethod`, `Multipart` and a header map, and `RequestSuite`/`EndpointSuite`
  assert on them.
- **`scaladon-cats`** — `Mastodon.apply`/`Mastodon.anonymous` and `EndpointRunner` take `Host` and `BearerToken`;
  `instances.scala` defines `Show[BearerToken]` as `BearerToken(**redacted**)`, the safe rendering that the opaque
  type exists to support.
- **`scaladon-http4s`** — `MastodonHttp4s.resource(host: Host, token: BearerToken)` is the public entry point and the
  only place these values become library-specific types.

The dependency direction is one-way: `core` never imports `circe`, `cats` or `http4s`, so replacing the transport
leaves this package untouched.
