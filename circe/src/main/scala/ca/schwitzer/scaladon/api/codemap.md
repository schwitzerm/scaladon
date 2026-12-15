# circe/src/main/scala/ca/schwitzer/scaladon/api/

## Responsibility

Defines `Endpoint[A]`, the project's representation of "one API call": a final case class holding everything needed to build an HTTP request and to decode its answer, plus an object of smart constructors for the shapes Mastodon uses (`GET`, JSON `POST`/`PATCH`, form `POST`/`PUT`/`PATCH`, unit-returning calls, `multipart/form-data`). It contains no effects and no URL assembly — URLs are built downstream.

## Design

`Endpoint[A]` is **data, not behavior**; the scaladoc calls it an initial algebra whose interpreter is `EndpointRunner`:

```scala
final case class Endpoint[A](
    method: HttpMethod,
    path: String,
    query: List[(String, String)],
    body: Option[Json],
    authenticated: Boolean,
    decode: Json => Either[ApiError, A],
    form: Option[List[(String, String)]] = None,
    multipart: Option[Multipart] = None
)
```

- `path` is relative (`/api/v1/statuses`); `query` is an ordered pair list; body has three mutually exclusive carriers — `body` (JSON), `form` (`application/x-www-form-urlencoded`) and `multipart`.
- `authenticated` says whether a bearer token is required; it does **not** carry the token. The interpreter either attaches one or fails with `ApiError.NotAuthenticated`.
- `decode` is a stored function closing over a circe `Decoder`, so decoding is part of the description and the value stays inspectable.
- `withQuery(params: (String, String)*)` is a `copy`-based combinator that appends query pairs; it is the only instance method.
- Constructors are curried-free static factories on the companion, all requiring a `Decoder[A]` except the unit ones:
  `get[A: Decoder](path, query = Nil, authenticated = true)`, `post[A: Decoder](path, body: Json, authenticated = true)`, `patch[A: Decoder](...)`, `postForm[A: Decoder](path, fields, ...)`, `putForm[A: Decoder](...)`, `patchForm[A: Decoder](...)`, `unit(method, path, body = None, ...)`, `unitForm(method, path, fields, ...)`, and `multipart[A: Decoder](method, path, parts: List[MultipartPart], ...)`.
- `unit`/`unitForm` set `decode = _ => Right(())`, matching endpoints that answer `{}`; `multipart` wraps the parts in `Multipart(parts)`.
- The private `decodeWith[A](using decoder: Decoder[A]): Json => Either[ApiError, A]` is the single bridge from circe: it runs `decoder.decodeJson(json)` and maps `DecodingFailure` to `ApiError.Decode(failure.message)`.
- The set of constructors is deliberately per-verb rather than a generic builder, because each combination defines which body carrier is legal.

## Flow

Callers (in `scaladon-cats`) define endpoints as values, e.g. `Endpoint.get[List[Announcement]]( "/api/v1/announcements")` or `Endpoint.unit(HttpMethod.DELETE, path)`, optionally refined with `withQuery`. The value is passed to `EndpointRunner.run`/`runWithResponse`, which:

1. checks `authenticated` against the runner's `Option[BearerToken]`;
2. calls `build`, producing a `Request` with `url = host.baseUrl + path + queryString(query)` and copying `method`, `body`, `form`, `multipart` verbatim;
3. in `interpret`, after the transport returns, parses `Response.json` and feeds the result to `decode` (an empty body is substituted with `Json.obj()` so unit endpoints succeed).

No code in this file reads the network, the clock, or configuration; the only mutation is the `copy` inside `withQuery`.

## Integration

- Imports `io.circe.{Decoder, Json}`, `ca.schwitzer.scaladon.domain.ApiError` and `ca.schwitzer.scaladon.http.{HttpMethod, Multipart, MultipartPart}` — all from `core`; the circe dependency is shared with the sibling `codec` package.
- Instantiated and interpreted by `scaladon-cats` (`ca.schwitzer.scaladon.api.EndpointRunner` and the per-resource algebras such as `Announcements`, `Statuses`, `OAuth`).
- Because it stores `Json`/`Multipart`/`HttpMethod` but never a transport client, the same value works against a stub backend, a test double, or http4s.
