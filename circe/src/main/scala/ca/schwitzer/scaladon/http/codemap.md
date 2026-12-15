# circe/src/main/scala/ca/schwitzer/scaladon/http/

## Responsibility

The circe-typed transport values: `Request` (a fully assembled outgoing HTTP request) and `Response` (an incoming status/body/headers triple). Both are plain case classes — no client, no policy — that let the effect layer exchange HTTP data without naming http4s. `Request` also owns the log-redaction policy; `Response` owns body parsing and header lookup.

## Design

`Request`:

```scala
final case class Request(
    method: HttpMethod,
    url: String,
    headers: Map[String, String] = Map.empty,
    body: Option[Json] = None,
    form: Option[List[(String, String)]] = None,
    multipart: Option[Multipart] = None
)
```

- `url` is expected to be **absolute** (scheme, host, path and query already assembled) — the contract is stated in the scaladoc; assembly happens in `EndpointRunner.build`.
- `withHeader(name, value)` is the `copy`-based builder, used to attach `Authorization`.
- `body`/`form`/`multipart` repeat the three carriers of `Endpoint`, so a request can be JSON, form-encoded, or multipart, but never two at once by construction.
- `toString` is the sanctioned rendering for logs and is redaction-first: headers are sorted case-insensitively, values of `Authorization`/`Proxy-Authorization` (set `credentialHeaders`) rendered as `**redacted**`; form fields whose *last bracketed segment* matches `credentialFormFields` (`client_secret`, `code`, `refresh_token`, `access_token`, `password`, `token`, `code_verifier`, `auth`) are redacted, so nested keys like `subscription[keys][auth]` are covered; body and multipart are reduced to `present`/`absent`. Helper `lastFormSegment` implements that bracketed-key match.
- The header map still stores the raw `Authorization` value, because that is the wire contract; the scaladoc notes a future protocol seam should replace this storage with a typed token.

`Response`:

```scala
final case class Response(status: HttpStatus, body: String, headers: Map[String, String] = Map.empty)
```

- `body` is left as raw `String`; decoding is explicitly the API layer's job.
- `header(name)` performs a case-insensitive lookup: it lowercases the wanted name and collects the first matching key (also lowercase-compared), which keeps the stored map as received while lookups stay tolerant.
- `json: Either[ApiError, Json]` parses with `io.circe.parser.parse`, mapping parser failure to `ApiError.Decode(failure.message)`; it does not consider status.
- Headers are retained rather than dropped so `Retry-After` and future error metadata remain reachable.

## Flow

Outbound: `Endpoint` (in `api/`) + `Host` + optional `BearerToken` → `EndpointRunner.build` → `Request(method, url, body, form, multipart)` with `Authorization` added via `withHeader` → handed to an `HttpBackend[F]`, which converts it to its own transport type.

Inbound: transport → `Response(status, body, headers)` → `EndpointRunner.interpret` checks `status.isSuccess`; on success it uses `Response.json` (substituting `Json.obj()` for an empty body) and then `endpoint.decode`; on failure it builds `ApiError.RateLimited` (code 429, reading `Response.header("Retry-After")`) or `ApiError.Http(status, message, body)`, extracting `error` from the JSON body.

`runWithResponse` surfaces the untouched `Response` to callers who need headers (e.g. `Mastodon-Async-Refresh` on status context).

## Integration

- `Request` uses `HttpMethod` and `Multipart`, `Response` uses `HttpStatus`, both from `core` (`ca.schwitzer.scaladon.http` and `ca.schwitzer.scaladon.domain`); circe supplies `Json` (and `io.circe.parser` for `Response.json`).
- `Request` is constructed by `EndpointRunner.build` and consumed by `HttpBackend[F]` implementations (`scaladon-cats` for the abstraction, `scaladon-http4s` for the only real backend); `Response` is produced by those backends and consumed by `EndpointRunner.interpret`.
- This package is the seam that keeps http4s out of `scaladon-circe`: an http4s request/response never appears here, only method/url/headers/body on the way out and status/body/headers on the way in.
