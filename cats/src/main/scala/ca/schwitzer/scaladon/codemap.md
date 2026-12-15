# cats/src/main/scala/ca/schwitzer/scaladon/

## Responsibility

The package root of the effect layer: it defines the client value itself and the Cats instances for core types. Every
namespace algebra lives in `api/`, the transport typeclass in `http/`, and the `Future` bridge in `translation/`; this
level is only what ties them into a single, translatable value.

## Design

`Mastodon[F[_]]` is a `final case class` with one field per namespace algebra, all of type `Xxx[F]`:

`statuses`, `instances`, `accounts`, `profile`, `timelines`, `collections`, `notifications`, `oauth`, `media`,
`scheduledStatuses`, `asyncRefreshes`, `polls`, `search`, `favourites`, `blocks`, `mutes`, `followRequests`, `reports`,
`lists`, `filters`, `markers`, `announcements`, `trends`, `suggestions`, `push`.

Design consequences that the source states explicitly:

- It is a plain value: no namespace closes over mutable state, so a client can be shared, transformed and tested.
- Access is by field, not by method — `client.statuses.fetch(id)`, `client.timelines.home(...)`.
- Adding a namespace means a field here plus wiring in `fromRunner` and `mapK`; the case class is the single registry of
  what the client supports.

`mapK[G[_]: MonadThrow](transform: F ~> G): Mastodon[G]` is a natural transformation over the whole client: it rebuilds
the case class, calling each field's own `mapK(transform)`. No request, decoder or error mapping is rebuilt.

Constructors are on the companion:

- `Mastodon.live[F: MonadThrow](backend: HttpBackend[F], host: Host, token: BearerToken): Mastodon[F]` — builds
  `EndpointRunner(backend, host, Some(token))` and delegates to `fromRunner`.
- `Mastodon.anonymous[F: MonadThrow](backend, host): Mastodon[F]` — builds `EndpointRunner.anonymous(backend, host)`
  (no token), so public endpoints work and authenticated ones fail with `ApiError.NotAuthenticated` before any request.
- `private def fromRunner[F: MonadThrow](runner: EndpointRunner[F]): Mastodon[F]` — the single wiring point, calling
  `Xxx.live(runner)` for all 25 namespaces.

`instances.scala` is an `object instances` of `given` Cats instances for core values, which cannot live in
`scaladon-core` without putting Cats on the core classpath: `Eq[Id]`, `Order[Id]` (by `value`), `Show[Id]`,
`Show[Visibility]`, `Show[QuoteState]`, `Show[QuoteApprovalPolicy]`, `Show[PreviewCardType]`, `Show[HttpStatus]` (by
`code`), and `Show[BearerToken]`, which renders `"BearerToken(**redacted**)"` so tokens cannot leak into logs. They are
brought into scope with `import ca.schwitzer.scaladon.instances.*`.

## Flow

Construction: caller supplies an `HttpBackend[F]`, a `Host` and optionally a `BearerToken` → `Mastodon.live` /
`Mastodon.anonymous` → one `EndpointRunner[F]` → `fromRunner` → 25 `Live*` algebras sharing that runner → `Mastodon[F]`.

Use: `Mastodon[F]` field → algebra method → `EndpointRunner` → `HttpBackend.run` → decoded `F[A]`.

Translation: `client.mapK(fToG)` → each namespace's `mapK` → each `Live*` rebuilt around `EndpointRunner.mapK` → the
runner rebuilt around `HttpBackend.mapK` → `Mastodon[G]`.

## Integration

- Uses `cats.~>` and `cats.MonadThrow` from cats-core; `EndpointRunner` and `HttpBackend` from the sibling packages;
  `Host`, `BearerToken` and `HttpStatus` from `scaladon-core`; domain values (`Id`, `Visibility`, `QuoteState`,
  `QuoteApprovalPolicy`, `PreviewCardType`) from `scaladon-core`.
- Exposes the public entry point consumed by `scaladon-http4s`: `MastodonHttp4s.resource` calls `Mastodon.live`. The
  root `scaladon` aggregate depends on this project and is the published compatibility surface.
- Per-namespace detail lives in [api/codemap.md](api/codemap.md); the transport in [http/codemap.md](http/codemap.md);
  effect translation in [translation/codemap.md](translation/codemap.md).
