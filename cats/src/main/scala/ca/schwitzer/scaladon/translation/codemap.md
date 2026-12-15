# cats/src/main/scala/ca/schwitzer/scaladon/translation/

## Responsibility

The bridge between a `Future`-based transport and effect-polymorphic code. It lets an existing `HttpRequest =>
Future[HttpResponse]` transport be wrapped as `HttpBackend[Future]` and lifted into `IO` without rewriting it, so the
pure API layers above never learn that a `Future` was involved. The reverse direction keeps a `Future`-based API
consumable from an `IO`-based transport.

This is the only package in `scaladon-cats` that imports `cats.effect` — and it is confined to `IO` and
`cats.effect.std.Dispatcher`, not `Async`.

## Design

`object FutureTranslation` is a small, total utility:

- `val futureToIO: Future ~> IO` — a natural transformation whose `apply` is `IO.fromFuture(IO.pure(fa))`;
- `def ioToFuture(using dispatcher: Dispatcher[IO]): IO ~> Future` — `dispatcher.unsafeToFuture(fa)`;
- `def ioFromFuture[A](future: => Future[A]): IO[A]` — `IO.fromFuture(IO(future))`, i.e. the by-name `Future` is started
  lazily inside the `IO`;
- `def futureFromIO[A](io: IO[A])(using dispatcher: Dispatcher[IO]): Future[A]` — the demotion;
- `def futureBackendToIO(backend: HttpBackend[Future]): HttpBackend[IO]` — `backend.mapK(futureToIO)`;
- `def ioBackendToFuture(backend: HttpBackend[IO])(using dispatcher: Dispatcher[IO]): HttpBackend[Future]` —
  `backend.mapK(ioToFuture)`.

The design composes `HttpBackend.mapK` (see `http/codemap.md`) with a `~>`; no request/response translation happens, and
the runner, namespaces and `Mastodon` value are reused unchanged. `Dispatcher` is required only for the `IO ~> Future`
direction, because turning a lazy, cancelable effect into an eager, non-cancelable `Future` needs a runtime to run it.

The source is explicit about the asymmetry: `Future` is eager and not cancelable, `IO` is lazy and cancelable. Lifting
(`futureToIO`) is safe — it wraps an already-eager computation in a lazy, cancelable shell; demoting (`ioToFuture`)
loses cancellation. Note that `EndpointRunner` deliberately lets `CancellationException` escape its `adaptError`, so
lifting a `Future` transport preserves that behaviour without inventing `ApiError.Transport` values for cancellation.

## Flow

Lifting a legacy transport:

1. Wrap the existing function as `HttpBackend.of[Future](req => legacyClient(req))`.
2. `FutureTranslation.futureBackendToIO(backend)` → `HttpBackend[IO]` via `mapK(futureToIO)`.
3. `Mastodon.live(ioBackend, host, token)` → the ordinary `IO`-based client; request construction, `EndpointRunner`
   interpretation and decoding are identical to a native `IO` backend.

Demoting an `IO` transport for an old consumer: obtain a `Dispatcher[IO]`, call
`ioBackendToFuture(backend)` and use the resulting `HttpBackend[Future]`; cancellation is no longer available.

## Integration

- Depends on `cats-core` (`~>`), `cats-effect` (`IO`, `Dispatcher`), `scala.concurrent.Future` and
  `ca.schwitzer.scaladon.http.HttpBackend`; nothing else from the project is referenced.
- Must not pull in http4s, fs2 or log4cats — `BuildGuard` in `build.sbt` enforces this for the whole `cats` project.
- Reachable by users of `scaladon-cats` and the root aggregate. `scaladon-http4s` works in `Async[F]` directly and
  does not need this bridge; the doc comment on `HttpBackend` names this package as the canonical example of
  `mapK`-based translation.
- Parent map: [../codemap.md](../codemap.md); the seam being translated: [../http/codemap.md](../http/codemap.md).
