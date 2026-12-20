# Rust core: structure

**Read when:** changing anything in `core/`, or using the core's API, errors or traits from another component.
**Covers:** the core's public contracts (`Client` and `Session`, calls, errors, `PlayerBackend`, `SecretStore`), its runtime, servers and sign-in, caching, user changes, image URLs, logging, playback decisions and persistent state.
**Project overview:** [structure.md](../structure.md).

`ephyra-core` holds every Jellyfin rule. Binding crates and UIs only forward to it.

```text
core/
├─ src/      the core's modules
├─ tests/    integration tests against recorded server responses, with fakes
└─ cli/      ephyra-cli: drives the core from a terminal, no UI
```

## Public API rules

- Jellyfin's API types (the shapes of its JSON) are private to the core. UIs see only the core's own types, so a server API change stays inside the core.
- **`uniffi` feature:** an optional Cargo feature that adds UniFFI annotations to the core's public types and functions. Only `ephyra-ffi-kotlin` turns it on; the desktop builds the core without it. CI builds and tests the core both ways.
- The public API stays within what UniFFI can express: no generics or borrowed types in exported signatures, shared objects behind `Arc`. The `uniffi` feature compiling is the check.

## Client and Session

The core exposes two facades.

| Facade | How many | Lives |
| --- | --- | --- |
| `Client` | One per app, created at launch | The process. Owns the runtime, persistent state and the server list; works signed out |
| `Session` | One per signed-in (server, user) pair | Until that user signs out or another is switched to |

```rust
let client = Client::new(config)?;                                   // at launch

// User selection screen: pick an account signed in before
let accounts = client.accounts().remembered().await?;                // Vec<Account>
let session = client.accounts().open(accounts[0].id.clone()).await?; // saved token; returns Arc<Session>

// Or add a server and sign in with a password
let server = client.servers().add("192.168.1.10".into()).await?;     // or one from servers().discover()
let creds = Credentials::Password { username, password };
let session = client.accounts().sign_in(server.id, creds).await?;    // returns Arc<Session>
```

- **Signing in, or opening a remembered account, returns the `Session`.** Whoever got it holds it; the `Client` has no getter for it.
- **A `Session` stays bound to its user.** Switching user or signing out ends it: its subscriptions end, and its calls return `Unauthorized`. Work started for one user can never show its data to, or write watched state for, another.
- **The platform tells the `Client`** when the network changes (`network_changed()`) and when the app returns to the foreground (`foregrounded()`). The `Client` passes it on to the current `Session`.
- **The facades hold no logic.** Core modules never reach each other through `Client` or `Session`.

## Calls

The core exposes three call shapes. Each binding crate turns them into state on its UI thread.

| Shape | Example | Use for |
| --- | --- | --- |
| One-shot async call | `library().load_item_details(id)` | Data a screen loads once |
| Subscription | `library().observe_home()` returns a `HomeSubscription` with `async fn next()` | Screens that update: cached data, then server data, then later changes |
| Command | `library().mark_watched(id)`, `PlaybackSession::report_progress(...)` | Actions; returns once the server has accepted it, or with the `CoreError` |

- **Pulled, not pushed.** UIs await `next()`. The core never calls into platform code from its own threads, except through the `PlayerBackend` and `SecretStore` traits.
- **Coarse.** One crossing per screen load or page.
- **Cancelable.** Dropping the handle of any core call stops its work. (A plain tokio handle does not; the core's handles do.)

## Runtime and threads

Network calls use `await` and hold no thread while waiting. Rust ships no event loop to resume them, so the core brings one: a tokio runtime, created by the `Client`. The async workers below *are* that event loop. Each app creates one `Client` at launch and keeps it for the life of the process; tests create their own.

| Threads | Count | For |
| --- | --- | --- |
| Async workers | 2 | All network and cache work, the server WebSocket |
| Blocking pool | at most 2 | SQLite, and `SecretStore` calls, so a slow keychain never holds an async worker |
| Log writer | 1 | Writing log files |

- Two workers, not one, so parsing a large response never delays a button press; no more, to stay light on the TV.
- Every exposed async function runs its work on the core's runtime and returns a handle that any caller can await, with no tokio of its own.
- Shared state (the memory cache) sits behind short locks, never held across an `.await`.
- mpv's and ExoPlayer's own decoding threads are outside this budget.

## Errors

Every core call that can fail returns a `CoreError`: a `kind` that names the failure, and a `detail` with the technical cause, for the error popup's "More details" button. UIs turn the kind into the message the user reads; the core never returns those sentences.

```rust
#[derive(Debug, thiserror::Error)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
#[error("{kind:?}: {detail}")]
pub struct CoreError {
    kind: ErrorKind,
    detail: String,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl CoreError {
    pub fn kind(&self) -> ErrorKind;
    pub fn detail(&self) -> String;
}

#[derive(Debug, Clone)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum ErrorKind {
    Offline,                                                      // no connection to the server
    Timeout,                                                      // request timed out
    Unauthorized,                                                 // signed out or token expired
    UntrustedCertificate { address: String, fingerprint: String, changed: bool },
    NotFound,                                                     // item not found
    Server { status: u16 },                                       // server error
    Unsupported { what: String },
    Storage,                                                      // local storage failed
    Internal { id: String },
}

pub type CoreResult<T> = Result<T, Arc<CoreError>>;
```

- **A struct, not an enum with `detail` in each variant,** so every platform reads `detail` the same way without matching on the kind first.
- **Behind an `Arc`:** UniFFI sends a struct as an error only when it is an object, and objects cross behind `Arc`. Every exported call returns `CoreResult<T>`, with or without the `uniffi` feature, so the API is the same in both builds.
- **`detail`:** when Jellyfin answered, its HTTP status and the error message in its response; otherwise the underlying cause, such as a refused connection, a DNS or TLS failure, or a SQLite error. Shown as is, in English, and not translated.
- **No secrets in `detail`.** The core strips access tokens and token parameters from it, by the same rule as [`StripSecrets`](#logging) in the logs.
- **Logged too.** The core logs every error it returns, with its detail.
- `Internal` also carries an id, logged with the cause, so a user can quote it in a bug report.
- Release builds use `panic = "abort"`.
- Retries live in the core; UIs offer a retry button that calls the same method again.

## Servers and sign-in

The UIs draw the screens; each platform supplies `SecretStore`, the device name, and a notice when the network changes.

### Servers and addresses

A server is its Jellyfin server id, its name, and an ordered list of addresses, such as a home address and a public one. Sign-in, cache and settings belong to the server id, so they hold whichever address is in use.

- **Adding a server:** picked from automatic discovery on the local network (Jellyfin's UDP broadcast), or typed. For a typed address the core fills in a missing scheme and port, then reads the server's public info for its id and name. An address whose id is already known is added to that server.
- **Choosing an address:** at launch the core uses the address that worked last and probes the others at the same time. If it fails, the first other address to answer takes over. When the network changes, the core probes again in list order, home first. If none answers, calls return `Offline`.
- **Id check first:** before sending the token to an address, the core checks that the server there has the expected id, since a home address can be a different machine on another network. This prevents accidents, not a deliberate attack; only HTTPS prevents that.
- **Switching while playing:** the current stream carries on. If it breaks, `PlaybackSession` builds a new `StreamPlan` with the new address at the same position.

### Signing in

| Method | How | Offered |
| --- | --- | --- |
| Quick Connect | The app shows a code, approved on a device already signed in | First on TV; hidden if the server has it turned off |
| Username and password | A form, with the server's public users to pick from | First on mobile and desktop; fallback on TV |

- Several servers, and several users per server. Each (server, user) pair has its own access token in `SecretStore`.
- **Remembered accounts:** after a sign-in the core keeps the user (id, name, server) in SQLite and their access token in `SecretStore`. The password is never stored. The account stays until that user signs out.
- The core generates one random installation id and derives a device id per user from it, because Jellyfin tracks sign-ins by device id and users sharing one can sign each other out.
- **Launch:** the app always opens the user selection screen. The core does not remember the last used user. The screen lists the users signed in on each server; picking one starts their `Session` with the saved token, with no password and no server check first. A revoked token fails with `Unauthorized`, and the UI shows sign-in.
- **Sign-out:** the core tells the server to revoke the token, then deletes it.

### Certificates and plain HTTP

- HTTPS uses the operating system's trusted certificates, then the certificate saved for that address, if any.
- **Self-signed certificates:** the core returns `UntrustedCertificate` with the fingerprint, and the UI shows a warning. If the user accepts, the core saves that one certificate for that address. If it later changes, `changed` is true and the UI shows a stronger warning; trust never carries over to a new certificate.
- **Every connection honours the saved certificate,** including the ones that do not go through the core. The platforms set it on theirs: [ExoPlayer and Coil](../android-shared/structure.md#network), [QML images](../desktop-ui/structure.md#images), [mpv](../desktop-player/structure.md#mpv).
- Plain HTTP is allowed, for home networks.

## Data and caching

The server is the source of truth. The core keeps a memory cache so screens show data at once, asks the server every time, and corrects the screen when the answer differs. A cached value may be briefly old; it never stays wrong.

### Memory cache

- Holds the current session's server data: items by id, and screen rows as lists of item ids, so one update to an item reaches every screen that shows it.
- Bounded: past a fixed size, the least recently used entries are dropped. Empty at every launch.
- The rest of the core uses the cache only through the **cache store** interface: async; items and lists by key, each with the time it was fetched. Any store can implement it, and the core runs unchanged on any of them:

  | Store | Status | Use |
  | --- | --- | --- |
  | Memory | Built now | The default: fast for the session, empty at launch |
  | SQLite | Possible later | Survives restarts, so a cold start can show data before the server answers |
  | Stacked | Possible later | Wraps two stores: reads memory first, then SQLite, and fills memory from SQLite. The likely end state if a disk cache is added |

  Cached types stay serializable so a SQLite store remains possible. Adding one changes no UI.

### Keeping it fresh

| When | The core |
| --- | --- |
| A screen opens | Sends cached data at once, asks the server, sends the answer if it differs. Skips asking if the data was fetched seconds ago |
| The server pushes a change over the WebSocket (`UserDataChanged`, `LibraryChanged`) | Drops the affected entries and re-fetches the open screens that show them. Covers changes made on other devices |
| The user makes a change | Sends it to the server, then updates the cache once it is accepted (below) |
| The app returns to the foreground or reconnects | Re-checks the open screens, since pushes sent during the gap are lost |

### User changes

Changes the user makes (watched, favorite, playback position) go to the server first. The screen updates only after the server accepts; there are no optimistic updates for now.

- **Accepted:** the core updates the item in the cache and re-fetches the rows that depend on it, such as Continue watching and Next up. Open subscriptions send the new data.
- **Rejected or unreachable:** nothing changes; the call returns the `CoreError`. No offline queue.
- **Playback position:** a failed progress report is replaced by the next one; the final stop report is retried, so the resume point is not lost.
- **Adding optimistic updates later** changes no API: commands already return once the server answers, and subscriptions already send each change. The change stays inside the core.

## Image URLs

The core builds image URLs; the platforms download, cache and draw them. Image bytes never pass through the core.

- **Requested at drawn size.** Each URL asks Jellyfin's image API for the exact pixel size and format the UI draws (for example `maxWidth=300&format=webp`), so the server resizes and the app downloads small files.
- **Safe to cache on disk.** Each URL carries the image's tag, a fingerprint that changes when the image changes. A changed image gets a new URL, so a cached image is never stale.
- **Same image, any address.** With each URL the core gives a cache key without the server address (server id, item, image type, tag, size), so a platform whose cache accepts a key does not download everything again when the address switches.

## Playback

The core decides what to play; the platform player opens a URL and reports events.

1. The platform probes its decoding capabilities once at start-up and hands them to the core.
2. The core builds a Jellyfin device profile and posts it with the PlaybackInfo request.
3. The server marks each media source direct play, direct stream (remux) or transcode.
4. The core picks the cheapest, takes the audio and subtitle tracks the server marked as default (chosen from the user's account preferences), and hands a `StreamPlan` to the `PlayerBackend`.
5. The backend sends `PlayerEvent`s; the core reports progress to the server.

```rust
/// Implemented in Kotlin (Media3, through UniFFI) and in ephyra-player (mpv, directly in Rust).
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait PlayerBackend: Send + Sync {
    fn load(&self, plan: StreamPlan, start_ms: u64);
    fn play(&self);
    fn pause(&self);
    fn seek(&self, position_ms: u64);
    fn select_audio(&self, track: TrackRef);
    fn select_subtitle(&self, track: Option<TrackRef>);
    fn stop(&self);
}

pub enum PlayerEvent {
    Ready { duration_ms: u64 },
    Playing,
    Paused,
    Buffering,
    Position { ms: u64 },
    Ended,
    Failed { code: PlayerErrorCode },
}
```

| Core (`PlaybackSession`) | Backend |
| --- | --- |
| Builds the device profile from reported capabilities | Probes capabilities |
| Picks direct play, direct stream or transcode | Opens the `StreamPlan` URL with hardware decoding |
| Starts with the server's default tracks; applies track changes the user makes during playback; builds a new plan when a track change needs a new stream | Switches tracks inside the current stream when asked |
| Reports start, progress and stop to the server | Renders video and subtitles; sends events |

- Backend methods return at once and may be called from any thread. Events are only queued to the core.
- `Position` events at most once a second; seek bars read position from the player.
- Pause, play and seek go straight from the UI to the player; track and quality changes go through `PlaybackSession`.

## Logging

All logs go through `tracing`, the standard Rust logging library. Every Rust crate logs with `tracing`'s macros; Kotlin, Qt and the players are bridged into it, so one log holds the whole app's timeline. The bridges are in their components' docs.

Log output is an interface, `LogSink`. Destinations implement it; extra behaviour is a decorator, a `LogSink` that wraps another one.

```rust
pub trait LogSink: Send + Sync {
    fn write(&self, record: &LogRecord); // level, target, message
}
```

```text
tracing → StripSecrets → FanOut → File
                                → Logcat or terminal (development builds)
```

| `LogSink` | Kind | Does | Lives in |
| --- | --- | --- | --- |
| `StripSecrets` | Decorator | Replaces the access tokens the core has loaded, and token parameters in URLs, with `***` | `ephyra-core` |
| `FanOut` | Combines sinks | Passes each record to several sinks | `ephyra-core` |
| File | Destination | Rotating files with a fixed total size, written by one background thread so logging never waits on disk | `ephyra-core` |
| Terminal | Destination | Desktop development builds and `ephyra-cli` | `ephyra-core` |
| Logcat | Destination | Android development builds | `ephyra-ffi-kotlin` |

- **Set up once, at launch, before the `Client` is created.** The core's setup function takes the log folder and any platform sinks, and builds the chain itself with `StripSecrets` outermost, so no destination can receive an unstripped record.
- **One `tracing` subscriber feeds the chain,** so it also covers Rust libraries that log with `tracing` directly. Bridges forward records as they are.
- **Level:** `info` in release builds.
- Passwords and Quick Connect secrets are also held in a type that prints as `***`: `StripSecrets` cannot search for a password, since a short one would match ordinary text.

## Where data lives

| What | Lives in |
| --- | --- |
| **Persistent state:** servers (addresses, trusted certificates), users, installation id, the app's own settings | SQLite, owned by the core. Never cached server data |
| Cached server data | Memory, for the session |
| Access token, the only run-time secret | Behind the `SecretStore` trait: the core asks, the platform stores |
| Playback preferences: audio and subtitle language, subtitle mode, remembering track choices | The user's Jellyfin account, on the server. The core reads them, and the app's settings screen edits them there |

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Two facades: `Client` (app-wide, works signed out) and `Session` (one signed-in user) | A user switch cannot leak one user's data into another's screens or write to the wrong account | UIs handle having no session; `Unauthorized` remains for revoked tokens |
| A small tokio runtime of its own (2 workers, up to 2 blocking threads) | Same behaviour in every app and in tests; Kotlin and Qt need no runtime of their own; a fixed, small thread count on the TV | Handles must be wrapped to stop work when dropped; a call from a UI is always a hop to another thread |
| UniFFI annotations in the core, behind the `uniffi` feature | Each type defined once; Kotlin bindings generated from it; the desktop builds the core without UniFFI | The public API is limited to what UniFFI can express; `cfg_attr` noise; the core is built two ways and CI tests both |
| Memory cache only; SQLite holds persistent state, not cached data | No stale data on disk, no cache schema to migrate; the cache costs a few MB | Cold start waits for the network, felt most on low-RAM TVs that kill background apps. Measure before adding a disk cache |
| Cache behind a store interface with interchangeable implementations | Memory, SQLite or both stacked, chosen without changing the rest of the core or any UI | An interface with one implementation for now; kept minimal |
| No optimistic updates for now: screens change after the server accepts | No pending-change layer, no undo, nothing to keep in step with Jellyfin's rules | Each action waits a round trip before the screen changes. Can be added later in the core without changing the API |
| No offline queue | No sync conflicts | Changes made without a connection fail |
| Playback preferences from the user's Jellyfin account | The server picks default tracks; same behaviour on every device and in Jellyfin's own clients; no local copy to sync | No per-device preferences (a local override can be added later) |
| Several addresses per server, chosen by the core | One sign-in works at home and away | Probing at launch and on network changes; an id check before the token is sent |
| Self-signed certificates trusted one at a time, after a warning | Home servers work without a public certificate; a changed certificate is noticed | Core, OkHttp, Qt and mpv must each be given the saved certificate |
| `tracing` for all logs, with Kotlin, Qt and the players bridged into it | An established library instead of our own; one timeline across languages | Four small bridges; one extra thread |
| Log output behind a `LogSink` interface, with decorators | Secret stripping in one place; new destinations and behaviours added without touching the others | A small interface of our own on top of `tracing` |
