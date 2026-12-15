# Rust core: structure

**Read when:** before changing `core/` outside the two FFI crates.
**Covers:** the Cargo workspace, crates, layers inside `jf-core`, threads, data flow, networking, storage, playback logic, image URLs and the core's budgets.
**Not here:** rules ([conventions.md](conventions.md)); how the core meets other components and the `PlayerBackend` contract ([docs/structure.md](../structure.md)); the FFI crates ([Android shared layer](../android-shared-layer/structure.md), [Desktop bridge](../desktop-bridge/structure.md)).

## Workspace

```text
core/
├─ Cargo.toml             workspace lints and release profile (panic = "abort")
├─ Cargo.lock             one lock file for every crate
├─ rust-toolchain.toml    pinned stable toolchain
├─ deny.toml              cargo-deny: licenses, advisories, bans
├─ crates/
│  ├─ jf-core/
│  ├─ jf-api-models/
│  ├─ jf-cli/
│  ├─ jf-test-support/
│  ├─ jf-ffi-kotlin/      Android shared layer
│  └─ jf-ffi-qt/          Desktop bridge
└─ benches/               criterion: JSON parsing, FFI round trip
```

| Crate | Role | Ends up in |
| --- | --- | --- |
| `jf-core` | `Client`, features, API client, store | Every app |
| `jf-api-models` | Jellyfin's OpenAPI models, generated and trimmed | `jf-core` only |
| `jf-cli` | Command-line tool to exercise the core against a real server | Developers only |
| `jf-test-support` | Fake server, recorded responses, fixtures | Tests only |

## Layers

```mermaid
%% Two thin facades sit on top; every rule lives inside jf-core.
%% Layers call downward only.
flowchart TD
    FFIKT["<b>jf-ffi-kotlin</b><br/>UniFFI, for the Android apps"]
    CLI["<b>jf-cli</b><br/>command-line tool for testing"]
    FFIQT["<b>jf-ffi-qt</b><br/>CXX-Qt, for the desktop app"]

    subgraph JFCORE["jf-core (layers call downward only)"]
        direction TB
        ENTRY["<b>Entry</b><br/>Client: the one entry point, one method per screen or action"]
        FEATURES["<b>Features</b><br/>session, library, playback, images, settings"]
        IO["<b>I/O</b><br/>api: reqwest, auth header, jf-api-models<br/>store: SQLite on its own thread"]
        DOMAIN["<b>Domain</b><br/>plain records and enums, no I/O, no async"]
        ENTRY --> FEATURES --> IO --> DOMAIN
    end

    FFIKT --> ENTRY
    CLI --> ENTRY
    FFIQT --> ENTRY
```

Generated `jf-api-models` types stop at the `api` layer, so a server API change touches one mapping file, not three apps.

## Runtime and threads

The core runs on a Tokio runtime with two worker threads on desktop and phone and one on the TV, plus one dedicated SQLite thread fed by a channel, because `rusqlite` blocks.

- **Start-up:** `Client::new` returns at once. Opening the database and warming the HTTP client happen on the runtime, so the first screen never waits on the UI thread.
- **No callbacks into the UI:** UIs pull state ([docs/structure.md](../structure.md#calls-between-the-core-and-the-uis)), so no Rust thread is ever attached to the JVM.
- **Bounded memory:** every in-memory cache is an LRU with a fixed size, and domain records are small owned values that are cheap to clone.

## Data flow

Every screen load is cache-then-network, so a screen paints from disk before the server answers.

1. A UI calls `observe_home()` and gets a subscription.
2. The core reads SQLite and publishes that state at once.
3. It fetches from the server, writes the result in one transaction and publishes again.
4. If the network fails, the cached state stays and an error kind is attached to it.

Each observable state lives in a `tokio::sync::watch` channel, so a slow UI only ever sees the latest value and nothing queues up. Every async function is safe to drop at any `.await`, so leaving a screen cancels its requests without leaving half a page in the cache.

## Networking

- **Client:** one shared `reqwest` client with rustls, connection pooling and gzip.
- **Auth:** Jellyfin's `MediaBrowser` authorization header with client name, device, device id, version and token on every request.
- **Small responses:** requests ask only for the fields a screen shows and page with start index and limit. Page sizes: 20 items per home row, 60 per library grid page (provisional, [plan.md](../plan.md)).
- **Retries:** idempotent GETs retry twice with backoff on `Offline` and `Timeout`. Playback reports are queued in SQLite and sent later; a stop report is never dropped.
- **Token in logs:** the token is a `secrecy::SecretString`; stream URLs carry it as `api_key`, which the log layer strips, and are logged at `debug` only.
- **Server versions:** only the `api` module knows versions; features ask for capabilities such as Quick Connect support.

## Storage

SQLite holds everything a screen needs to paint without the network, and nothing that can be rebuilt cheaply.

| Table | Holds | Kept until |
| --- | --- | --- |
| `servers`, `users` | Server list, user id, device id | Removed by the user |
| `items` | Item summaries and details shown on screens | Evicted by last use, under a size cap |
| `home_rows`, `library_pages` | Which items each row or page shows, with fetch time | Replaced on refresh |
| `user_data` | Resume position, watched, favourite | Updated by the server and local actions |
| `pending_reports` | Playback reports not yet sent | Sent |
| `settings` | User settings shared by all apps | Changed by the user |

Migrations are embedded in the binary and run on start-up. The access token is never stored here; it sits behind the `SecretStore` trait in the platform's secure storage. The device id is a random UUID made on first run and kept across updates.

## Playback

The core decides what to play; the platform's player only opens a URL and reports events.

- **Capabilities in, profile out:** the platform hands over one `Capabilities` record (video codecs with profiles, levels and maximum resolution, HDR formats, audio codecs, passthrough formats, subtitle formats it can draw). The core turns it into Jellyfin's device profile.
- **The play decision:** `PlaybackSession` calls PlaybackInfo, picks direct play, then direct stream, then transcode, and returns a `StreamPlan` with the URL and chosen tracks.
- **States:** Idle, Resolving, Loading, Playing, Paused, Buffering, then Ended or Failed. A track change that needs a new stream goes back to Resolving.
- **Progress:** a start report when the player is ready, a progress report every 10 seconds while playing and on pause, seek and track change, and a stop report that is always queued, never dropped.
- **Subtitles:** SRT and WebVTT are requested as separate streams and drawn by the player. Styled ASS needs a player that draws it; otherwise the server burns it in, which forces a transcode.
- **Backend:** the core drives the platform player through `PlayerBackend` ([docs/structure.md](../structure.md#playback)).

## Images

The core builds image URLs; it never downloads or decodes images. Each URL names the item, image type, exact slot width and height, quality and the image tag, so the same poster at the same size is one cache entry in every app, and a changed poster gets a new URL.

## Performance budgets

Release builds on the TV. Provisional ([plan.md](../plan.md)).

| Measure | Target | Measured with |
| --- | --- | --- |
| Home screen from cache, call to first published state | under 50 ms on the TV | `jf-cli` timing, tracing spans |
| Parse of a 60-item library page | under 5 ms on the TV | criterion bench |
| Core memory while browsing | under 20 MB on the TV | platform memory tools |
| One FFI round trip | measured, then kept stable | criterion bench in `benches/` |
