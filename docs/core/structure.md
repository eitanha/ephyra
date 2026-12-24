# Rust core: structure

**Read when:** changing anything in `core/`, or using it from another component.
**Covers:** the core's modules and the interfaces between them, its two facades, the rules of its public API, and where data lives. Each part has [its own doc](#the-parts).
**Project overview:** [structure.md](../structure.md).

`ephyra-core` holds every Jellyfin rule. No other component holds one.

```text
core/
├─ src/      the core's [modules](#modules)
├─ tests/    integration tests against recorded server responses, with fakes
└─ cli/      ephyra-cli: drives the core from a terminal, no UI
```

## The parts

| Doc | What it explains |
| --- | --- |
| [Calls and threads](calls.md) | The shapes a call can have, what stops when a page closes, and the core's threads |
| [Errors](errors.md) | The kinds of error, and when a request is repeated |
| [Servers and sign-in](servers.md) | Finding servers, choosing an address, accounts, the device id, certificates |
| [Server data](server-data.md) | How a page asks for items and marks them, and the requests behind it |
| [Caching](caching.md) | What is stored, when it is out of date, and how pages hear about changes |
| [Image URLs](images.md) | How a picture gets its address |
| [Playback](playback.md) | The player interface, choosing a stream, failures, and reports to the server |
| [Logging](logging.md) | The log files, secrets, crashes, and sending the logs |

## Modules

One crate, one folder in `src/` per module.

| Module | Its one job |
| --- | --- |
| `server` | Known servers: finding them, choosing which address to use |
| `account` | Signing in and out, the remembered users, and their preferences |
| `media` | What items are, how a page asks for them, and marking them |
| `cache` | Storing things, knowing what is out of date, and waking pages when something changes. Never asks the server |
| `image` | Building image URLs |
| `playback` | Deciding how to play an item, and reporting progress |
| `log` | Writing the log files, and sending them |
| `jellyfin` | Talking to a Jellyfin server: HTTP, WebSocket, its JSON. Private |
| `store` | Reading and writing SQLite. Private |
| `client` | Wiring: creates everything above and connects it. Holds what the UIs call: the `Client` and `Session` facades, and the session's `Library` |

**Features define the interfaces they need; `jellyfin` and `store` implement them.** A feature module never mentions HTTP, JSON or SQL, so it is tested with a small fake. Only `client` names concrete types.

| Interface | What it is for | Methods | Defined in | Implemented by |
| --- | --- | --- | --- | --- |
| `Library` | [Finding and marking items](server-data.md#library) | `find`, `count`, `genres`, `details`, `mark` | `media` | `jellyfin`, over HTTP; `Cached`, over any other `Library` |
| `CachedLibrary`, which extends `Library` | [What pages use](caching.md) | `cached`, `cached_count`, `cached_genres`, `cached_details`, `version`, `wait_for_change` | `media` | `Cached` |
| `Storage` | Where stored answers are kept | `get`, `put`, `clear` | `cache` | `Memory`; `store`, over SQLite |
| `Sheets` | [Where the previews of a video are](images.md#previews) | `sheet` | `image` | `jellyfin` |
| `Finder` | Finding servers | `discover`, `info` | `server` | `jellyfin`, over UDP and HTTP |
| `Known` | Remembering servers | `all`, `save`, `delete` | `server` | `store`, over SQLite |
| `Addresses` | Which address of a server works now | `current`, `lost` | `server` | `Reachable`, over `Finder` and `Known` |
| `Auth` | Signing in and out on a server, and whose token it is | `options`, `sign_in`, `user`, `sign_out` | `account` | `jellyfin`, over HTTP |
| `Credentials` | The server and the token of one account | `get` | `account` | `Opened`, which reads them once |
| `Codes` | Quick Connect codes | `request`, `approved` | `account` | `jellyfin`, over HTTP |
| `Remembered` | Remembering accounts | `all`, `save`, `delete` | `account` | `store`, over SQLite |
| `SecretStore` | Keeping access tokens | `get`, `put`, `delete` | `account` | Each platform |
| `Preferences` | The account's playback preferences | `get`, `save` | `account` | `jellyfin`, over HTTP |
| `Upload` | Sending the logs | `send` | `log` | `jellyfin`, over HTTP |
| `Streams` | Choosing a stream | `choose`, `release` | `playback` | `jellyfin`, over HTTP |
| `Reports` | Reporting a playback | `start`, `progress`, `stop` | `playback` | `jellyfin`, over HTTP |
| `PlayerBackend` | Playing a stream | `capabilities`, `load`, `select`, `stop` | `playback` | Each platform's player |

`Library` and `CachedLibrary` are separate because a server cannot answer `cached` or `wait_for_change`. Extending is not inheritance: it only means that a `CachedLibrary` must also be a `Library`.

## Client and Session

The core exposes two facades.

| Facade | How many | Offers | Lives |
| --- | --- | --- | --- |
| `Client` | One per app, created at launch | The servers, the accounts, image URLs, opening a session | The process. Starts [the runtime](calls.md#runtime-and-threads) and works signed out |
| `Session` | One per opened account | That user's library, image URLs and playback | Until it is closed |

```rust
let client = Client::new(secrets, folder, device)?;                 // at launch

// User selection screen: pick an account signed in before
let accounts = client.accounts().remembered().await?;               // Vec<Account>

// Or add a server and sign in
let server = client.servers().add("192.168.1.10".into()).await?;    // or one from servers().discover()
let account = client.accounts().sign_in(server.id, username, password).await?;   // returns an Account

// Both continue the same way
let session = client.open(account.id);                              // returns Arc<Session> at once
let items = session.library().find(query, 100).await?;
```

- **Only `Client::open` creates a `Session`.** Signing in returns an `Account`, so `account` knows nothing about sessions. Whoever opened the session holds it; the `Client` keeps no reference to it.
- **Opening does no work.** The saved token is read with the first request, once, so stored answers show without waiting for it. An account without a token fails with `Unauthorized`.
- **`session.account()` asks the server who the user is,** and remembers a new name or picture. It is how the first page knows that the saved token still works. `session.remembered_account()` is the account as this device knows it, so the bar at the top never waits for the server.
- **A `Session` is bound to its user for life.** It holds that user's token, so work started for one user can never show its data to, or write watched state for, another.
- **Closing a `Session` ends it.** Its WebSocket belongs to it and stops with it. There is no ended state: `Unauthorized` always means the UI should show sign-in.
- **One call after a gap.** The platform calls `client.reconnect()` when the network changes and when the app becomes visible again. Every open session listens for it, finds an address that works, opens its WebSocket again and marks its stored data as out of date.
- **The facades hold no logic.** Core modules never reach each other through `Client` or `Session`.
- **`session.library()` returns a small object,** `client::Library`, that passes each call on to the `CachedLibrary`, one line per method. UniFFI leaves out the methods a trait gets from the one it extends, so exporting the trait would give Kotlin no `find`. It also [spawns `mark`](server-data.md#user-changes), which is a command.

## Public API rules

- Jellyfin's API types (the shapes of its JSON) are private to the core. UIs see only the core's own types, so a server API change stays inside the core.
- **`uniffi` feature:** an optional Cargo feature that adds UniFFI annotations to the core's public types and functions. Only `ephyra-ffi-kotlin` turns it on; the desktop builds the core without it. CI builds and tests the core both ways.
- The public API stays within what UniFFI can express: no generics or borrowed types in exported signatures, shared objects behind `Arc`.
- **Checked from Kotlin.** CI generates the bindings and compiles them with the app. Still to come: a small Kotlin program that signs in to a fake server, opens a session and calls `find`. Some mistakes compile in Rust and fail only in Kotlin, or only at launch.

## Where data lives

| What | Lives in |
| --- | --- |
| Servers (addresses, trusted certificates) and remembered accounts | `ephyra.db`, SQLite, owned by the core |
| Stored answers, per user | `cache.db`, SQLite, owned by the core |
| Logs | `ephyra.log` and `ephyra.old.log`, written by the core |
| App settings | With whoever uses them. So far that is the platforms: DataStore on Android, `QSettings` on desktop |
| [Device id](servers.md#device-id) | Android: given by the system. Desktop: `QSettings` |
| Access token | Behind the `SecretStore` trait: the core asks, the platform stores |
| Playback preferences: audio and subtitle language, subtitle mode, remembering track choices | The user's Jellyfin account, on the server |

- **`cache.db` is never migrated.** If its version is not the expected one, or the file is broken, also when that shows only later, the core deletes it and starts empty. Only `ephyra.db` has migrations.
- **A setting the core needs is passed to it as an argument.** The core has no settings component.
- **Playback preferences** are read and changed through `session.preferences()`. Jellyfin resets every field missing from a save, so the core reads the account's whole configuration, changes only its own fields, and sends all of it back.

## Decisions

Each part's own decisions are in its doc.

| Decision | Buys | Costs |
| --- | --- | --- |
| Two facades: `Client` (app-wide, works signed out) and `Session` (one signed-in user) | A user switch cannot leak one user's data into another's screens or write to the wrong account | UIs handle having no session, and must close the one they opened; signing in takes two calls |
| UniFFI annotations in the core, behind the `uniffi` feature | Each type defined once; Kotlin bindings generated from it; the desktop builds the core without UniFFI | The public API is limited to what UniFFI can express; `cfg_attr` noise; the core is built two ways and CI tests both, plus the Kotlin bindings |
| Settings kept by whoever uses them | No settings component or API in the core | The same setting on Android and desktop is stored twice, once by each |
