# Rust core: structure

**Read when:** changing anything in `core/`, or using it from another component.
**Covers:** the core's modules and the interfaces between them, its two facades, the rules of its public API, and where data lives. Each part has [its own doc](#the-parts).
**Project overview:** [structure.md](../structure.md).

`ephyra-core` holds every Jellyfin rule. No other component holds one.

```text
core/
├─ src/          the core's [modules](#modules)
├─ migrations/   the tables of `ephyra.db`, one SQL file for each [version](#where-data-lives)
└─ tests/        integration tests against recorded server responses, with fakes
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

One crate, one folder in `src/` per module. There are three kinds, and `client` connects them.

**Features** say what Ephyra needs: the types, the interfaces, and the decorators over those. They know nothing about Jellyfin.

| Module | Its one job |
| --- | --- |
| `server` | Known servers: finding them, choosing which address to use |
| `account` | Signing in and out, the saved accounts, and their preferences |
| `library` | What items are, how a page asks for them, and marking them |
| `image` | Which picture something has, and where it is |
| `playback` | Deciding how to play an item, with which tracks and where its intro is, and reporting progress |
| `log` | Writing the log files, and sending them |

**Integrations** connect the features to a kind of server. There is one, `integrations/jellyfin/`. Private.

| In `integrations/jellyfin/` | Its one job |
| --- | --- |
| `api/` | Talking to a Jellyfin server: HTTP, WebSocket, its JSON. Knows nothing about Ephyra |
| `library/`, `images.rs`, `servers.rs`, `accounts.rs`, `playback/` | Implementing the interfaces of the feature with that name |
| `requests.rs`, `account_requests.rs`, `transport.rs`, `error.rs` | Sending the requests of `api/` through a [`server::Connection`](#requests-to-a-server), and turning its errors into [ours](errors.md) |
| `clocks.rs`, `with_clocks.rs` | Knowing what time each server has |

**Generic modules** could be used by any app.

| Module | Its one job |
| --- | --- |
| `cache` | Storing things, knowing what is out of date, and waking pages when something changes. Never asks the server |
| `database` | Opening a SQLite file, upgrading it, and running a job in a transaction. Knows no tables. Private |

`client` is the wiring: it creates everything above and connects it. It holds what the UIs call: the `Client` and `Session` facades, and the small objects they return, such as the session's `Library`.

### Where something goes

- **What talks to a server is in `integrations`,** in the file or folder of the feature it is for. A feature never imports `integrations`. An integration imports the features whose interfaces it implements.
- **What keeps our own data stays with its interface,** in a file named after what it is built on: `server/sqlite.rs`, `cache/memory.rs`. It is the same for every kind of server. `client` says which database file it is in.
- **Only those `sqlite.rs` files and `migrations/` mention SQL.** Everything else in a feature reaches them through interfaces, so it is tested with a small fake.
- **Only `client` names the types in `integrations`,** so nothing else imports it.

### Requests to a server

| Part | Knows | Does not know |
| --- | --- | --- |
| `jellyfin::api` | What a request looks like, and what its answer means | Which servers there are, and Ephyra's types and errors |
| `server::Connection` | Which address of a server works, and [when to send a request again](errors.md#retries) | What is sent. It gets a function that sends the request to one address |
| `jellyfin::Transport` | Both, for one request: `HttpTransport` sends the one through the other | What the answer means |
| `jellyfin::Requests` | How to read the answer. It logs what failed | How a request reaches its server |
| `jellyfin::AccountRequests` | The server and the token of one account, for everything that is asked for it | What is sent |

```rust
// api/items.rs: a function for each request. It says what the answer is
pub fn details(item: &str) -> Request<ItemDetails> {
    Request::get(format!("/Items/{item}"))
}

// In the integration: any request, to a server by its id
let details = self.requests.send(&server, Some(&token), api::items::details(&id.0)).await?;    // ItemDetails

// The same, to the server of an account and with its token
let details = self.account.send(api::items::details(&id.0)).await?;
```

- **`Transport` is an interface without the type of the answer,** so that a [decorator](../code-guide.md#decorators) fits around it. `WithClocks` is one: it remembers in `Clocks` what time each server has, from the `Date` header of its answers.
- **What is asked for an account goes through `AccountRequests`.** Its `send_with_server_id` also says which server answered. Only what needs the token itself, such as for the address of a stream, gets it from the `Credentials`.
- **A `Request` is a value that says nothing about the server or the user,** so the same one can be sent to another address.
- **`api/` has Jellyfin's own types,** such as `api::Item`, with Jellyfin's names. Its times are `Ticks`, which become a `Duration` in whole milliseconds, as players count. Only the files around it turn them into ours.

### Interfaces

| Interface | What it is for | Methods | Implemented by |
| --- | --- | --- | --- |
| `library::Source` | [Finding items](server-data.md#library) | `items`, `count`, `genres`, `details` | `jellyfin::Library`; `playback::WithTrackChoices` and `library::WithCaching`, over any other `Source`; `playback::WithSavedStops`, over a `Cached` |
| `library::Cached`, which extends `Source` | [What pages use](caching.md) | `cached_items`, `cached_count`, `cached_genres`, `cached_details`, `version`, `wait_for_change` | `library::WithCaching`; `playback::WithSavedStops`, over any other `Cached` |
| `library::MarkStore` | Keeping [the marks](server-data.md#user-changes) of items, as watched or favorite | `save` | `jellyfin::MarkStore`; `playback::WithForgottenStops`, over any other `MarkStore` |
| `image::Finder` | [Where a picture is](images.md) | `url` | `jellyfin::ImageFinder` |
| `image::SheetFinder` | [Where the previews of a video are](images.md#previews) | `sheet` | `jellyfin::SheetFinder` |
| `server::Finder` | Finding servers of one kind, and what a typed address can mean | `discover`, `candidates`, `info` | `jellyfin::ServerFinder`, over UDP and HTTP |
| `server::Store` | Keeping the known servers | `all`, `get`, `save`, `delete` | `server::SqliteStore` |
| `server::Addresses` | Which address of a server works now | `current`, `mark_unreachable`, `forget` | `server::WorkingAddresses`, over `Finder` and `Store` |
| `account::Auth` | Signing in and out on a server, and whose token it is | `sign_in_options`, `sign_in`, `user`, `sign_out` | `jellyfin::Auth` |
| `account::Codes` | Quick Connect codes | `request`, `wait_for_approval` | `jellyfin::Codes` |
| `account::Credentials` | The server and the token of one account | `get` | `account::OpenAccount`, which reads them once |
| `account::Store` | Keeping the accounts of this device | `all`, `save`, `update`, `delete` | `account::SqliteStore` |
| `account::SecretStore` | Keeping access tokens | `get`, `put`, `delete` | Each platform |
| `account::Preferences` | The account's playback preferences | `get`, `save` | `jellyfin` |
| `cache::Store` | Keeping stored answers | `get`, `put`, `clear` | `cache::SqliteStore`, `cache::MemoryStore` |
| `log::Upload` | Sending the logs | `send` | `jellyfin` |
| `playback::Streams` | Selecting a stream | `select`, `release` | `jellyfin::Streams` |
| `playback::Reports` | Reporting a playback | `start`, `progress`, `stop` | `jellyfin::Reports` |
| `playback::TrackChoiceStore` | Keeping [the tracks chosen for a show](playback.md#tracks-for-a-whole-show) | `get`, `save` | `jellyfin::TrackChoiceStore` |
| `playback::IntroFinder` | [Where an intro is](playback.md#intros) | `intro` | `jellyfin::IntroFinder` |
| `playback::StopStore` | Keeping [where the user left](playback.md#where-the-user-left) | `all`, `save`, `delete` | `playback::SqliteStopStore` |
| `playback::StopSender` | Bringing [a stop](playback.md#sending-it-later) to the server, if it still counts | `send` | `playback::CheckedStopSender`, over `Source`, `Reports` and `Clock` |
| `playback::Clock` | What time it is on the server | `now` | `jellyfin::Clock` |
| `playback::PlayerBackend` | Playing a stream | `capabilities`, `load`, `select`, `stop` | Each platform's player |

`Source` and `Cached` are separate because a server cannot answer `cached_items` or `wait_for_change`. Extending is not inheritance: it only means that a `Cached` must also be a `Source`.

## Client and Session

The core exposes two facades.

| Facade | How many | Offers | Lives |
| --- | --- | --- | --- |
| `Client` | One per app, created at launch | The servers, the accounts, image URLs, opening a session | The process. Starts [the runtime](calls.md#runtime-and-threads) and works signed out |
| `Session` | One per opened account | That user's library, [marks](server-data.md#user-changes) and [chosen tracks](playback.md#tracks-for-a-whole-show), playback, [intros](playback.md#intros) and [previews](images.md#previews) | Until it is closed |

```rust
let client = Client::new(secrets, folder, device)?;                 // at launch

// User selection screen: pick an account signed in before
let accounts = client.accounts().saved().await?;                    // Vec<Account>

// Or add a server and sign in
let server = client.servers().add("192.168.1.10".into()).await?;    // or one from servers().discover()
let account = client.accounts().sign_in(server.id, username, password).await?;   // returns an Account

// Both continue the same way
let session = client.open_session(account.id);                      // returns Arc<Session> at once
let items = session.library().items(query, 100).await?;
```

- **Only `Client::open_session` creates a `Session`.** Signing in returns an `Account`, so `account` knows nothing about sessions. Whoever opened the session holds it; the `Client` keeps no reference to it.
- **Opening does no work.** The saved token is read with the first request, once, so stored answers show without waiting for it. An account without a token fails with `Unauthorized`.
- **`session.account()` asks the server who the user is,** and remembers a new name or picture. It is how the first page knows that the saved token still works. `session.saved_account()` is the account as this device knows it, so the bar at the top never waits for the server.
- **A `Session` is bound to its user for life.** It holds that user's token, so work started for one user can never show its data to, or write watched state for, another.
- **Closing a `Session` ends it.** Its WebSocket belongs to it and stops with it. There is no ended state: `Unauthorized` always means the UI should show sign-in.
- **One call after a gap.** The platform calls `client.reconnect()` when the network changes and when the app becomes visible again. Every open session listens for it, finds an address that works, opens its WebSocket again and marks its stored data as out of date.
- **The facades hold no logic.** Core modules never reach each other through `Client` or `Session`.
- **`session.library()` returns a small object,** `client::Library`, that passes each call on to the `library::Cached`, one line per method. UniFFI leaves out the methods a trait gets from the one it extends, so exporting the trait would give Kotlin no `items`.
- **What the user changes has objects of its own,** beside the library, which only reads: `session.marks()` for [marks](server-data.md#user-changes), and `session.saved_tracks()` for [the tracks chosen for a show](playback.md#tracks-for-a-whole-show). `library::Marks` and `playback::SavedTracks` run each call as a [command](calls.md#calls-that-stop).

## Public API rules

- Jellyfin's API types (the shapes of its JSON) are private to the core. UIs see only the core's own types, so a server API change stays inside the core.
- **`uniffi` feature:** an optional Cargo feature that adds UniFFI annotations to the core's public types and functions. Only `ephyra-ffi-kotlin` turns it on; the desktop builds the core without it. CI builds and tests the core both ways.
- The public API stays within what UniFFI can express: no generics or borrowed types in exported signatures, shared objects behind `Arc`.
- **Checked from Kotlin.** CI generates the bindings and compiles them with the app. Still to come: a small Kotlin program that signs in to a fake server, opens a session and calls `items`. Some mistakes compile in Rust and fail only in Kotlin, or only at launch.

## Where data lives

| What | Lives in |
| --- | --- |
| Servers (addresses, trusted certificates) and saved accounts | `ephyra.db`, SQLite, owned by the core |
| [Where the user left a video](playback.md#where-the-user-left), per account, until the server has it | `ephyra.db` too |
| Stored answers, per user | `cache.db`, SQLite, owned by the core |
| Logs | `ephyra.log` and `ephyra.old.log`, written by the core |
| App settings | With whoever uses them. So far that is the platforms: DataStore on Android, `QSettings` on desktop |
| [Device id](servers.md#device-id) | Android: given by the system. Desktop: `QSettings` |
| Access token | Behind the `SecretStore` trait: the core asks, the platform stores |
| Playback preferences: audio and subtitle language, subtitle mode, remembering track choices | The user's Jellyfin account, on the server |
| [The audio and subtitles chosen for each show](playback.md#tracks-for-a-whole-show) | The same account, in its display preferences for that show |

- **`cache.db` is never migrated.** If its version is not the expected one, or the file is broken, also when that shows only later, the core deletes it and starts empty. Only `ephyra.db` has migrations.
- **A change to `ephyra.db` is a new file in `core/migrations/ephyra/`,** such as `0004_name.sql`. Its number is the version the file has after it, and SQLite keeps that number in the file, so each migration runs once. One that was released never changes, since devices that ran it do not run it again. A test fails when one is edited. They are built into the core: an installed app has no folder to read them from.
- **What `ephyra.db` keeps as JSON is read by later versions too,** so a new field in a `SavedStop` needs a default. A test reads what the first version wrote.
- **A setting the core needs is passed to it as an argument.** The core has no settings component.
- **Playback preferences** are read and changed through `session.preferences()`. Jellyfin resets every field missing from a save, so the core reads the account's whole configuration, changes only its own fields, and sends all of it back.

## Decisions

Each part's own decisions are in its doc.

| Decision | Buys | Costs |
| --- | --- | --- |
| Two facades: `Client` (app-wide, works signed out) and `Session` (one signed-in user) | A user switch cannot leak one user's data into another's screens or write to the wrong account | UIs handle having no session, and must close the one they opened; signing in takes two calls |
| UniFFI annotations in the core, behind the `uniffi` feature | Each type defined once; Kotlin bindings generated from it; the desktop builds the core without UniFFI | The public API is limited to what UniFFI can express; `cfg_attr` noise; the core is built two ways and CI tests both, plus the Kotlin bindings |
| Everything about Jellyfin in one integration, apart from the features | One place to look for what Jellyfin does; the features are tested without it; another kind of server would be one more folder | A feature and its Jellyfin part are in two folders; Jellyfin's items are turned into ours, field by field |
| Each module keeps its own data, over a `database` that knows no tables | What a module stores and how is in its own folder | The tables are not: they are in the migrations of the file, since they have one order and one version for all modules |
| Settings kept by whoever uses them | No settings component or API in the core | The same setting on Android and desktop is stored twice, once by each |
