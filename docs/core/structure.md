# Rust core: structure

**Read when:** changing anything in `core/`, or using the core's API, errors or traits from another component.
**Covers:** the core's modules, its public contracts (`Client` and `Session`, calls, errors, `PlayerBackend`, `SecretStore`), its runtime, servers and sign-in, caching, user changes, image URLs, logging, playback decisions and persistent state.
**Project overview:** [structure.md](../structure.md).

`ephyra-core` holds every Jellyfin rule. No other component holds one.

```text
core/
├─ src/      the core's [modules](#modules)
├─ tests/    integration tests against recorded server responses, with fakes
└─ cli/      ephyra-cli: drives the core from a terminal, no UI
```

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
| `Library` | Finding and marking items | `find`, `details`, `mark` | `media` | `jellyfin`, over HTTP; `Cached`, over any other `Library` |
| `CachedLibrary`, which extends `Library` | What pages use | `cached`, `cached_details`, `version`, `wait_for_change` | `media` | `Cached` |
| `Storage` | Where stored answers are kept | `get`, `put`, `clear` | `cache` | `store`, over SQLite |
| `Finder` | Finding servers | `discover`, `info` | `server` | `jellyfin`, over UDP and HTTP |
| `Known` | Remembering servers | `all`, `save`, `delete` | `server` | `store`, over SQLite |
| `Auth` | Signing in and out on a server | `options`, `sign_in`, `sign_out` | `account` | `jellyfin`, over HTTP |
| `Codes` | Quick Connect codes | `request`, `approved` | `account` | `jellyfin`, over HTTP |
| `Remembered` | Remembering accounts | `all`, `save`, `delete` | `account` | `store`, over SQLite |
| `SecretStore` | Keeping access tokens | `get`, `put`, `delete` | `account` | Each platform |
| `Preferences` | The account's playback preferences | `get`, `save` | `account` | `jellyfin`, over HTTP |
| `Upload` | Sending the logs | `send` | `log` | `jellyfin`, over HTTP |
| `Streams` | Choosing a stream | `choose` | `playback` | `jellyfin`, over HTTP |
| `Reports` | Reporting a playback | `start`, `progress`, `stop` | `playback` | `jellyfin`, over HTTP |
| `PlayerBackend` | Playing a stream | `capabilities`, `load`, `select`, `stop` | `playback` | Each platform's player |

`Library` and `CachedLibrary` are separate because a server cannot answer `cached` or `wait_for_change`. Extending is not inheritance: it only means that a `CachedLibrary` must also be a `Library`.

## Public API rules

- Jellyfin's API types (the shapes of its JSON) are private to the core. UIs see only the core's own types, so a server API change stays inside the core.
- **`uniffi` feature:** an optional Cargo feature that adds UniFFI annotations to the core's public types and functions. Only `ephyra-ffi-kotlin` turns it on; the desktop builds the core without it. CI builds and tests the core both ways.
- The public API stays within what UniFFI can express: no generics or borrowed types in exported signatures, shared objects behind `Arc`.
- **Checked from Kotlin.** CI generates the bindings, compiles them, and runs a small Kotlin program that signs in to a fake server, opens a session and calls `find`. Some mistakes compile in Rust and fail only in Kotlin, or only at launch.

## Client and Session

The core exposes two facades.

| Facade | How many | Offers | Lives |
| --- | --- | --- | --- |
| `Client` | One per app, created at launch | The servers, the accounts, image URLs, opening a session | The process. Owns the runtime and works signed out |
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
- **A `Session` is bound to its user for life.** It holds that user's token, so work started for one user can never show its data to, or write watched state for, another.
- **Closing a `Session` ends it.** Its WebSocket belongs to it and stops with it. There is no ended state: `Unauthorized` always means the UI should show sign-in.
- **One call after a gap.** The platform calls `client.reconnect()` when the network changes and when the app becomes visible again. Every open session listens for it, finds an address that works, opens its WebSocket again and marks its stored data as out of date.
- **The facades hold no logic.** Core modules never reach each other through `Client` or `Session`.
- **`session.library()` returns a small object,** `client::Library`, that passes each call on to the `CachedLibrary`, one line per method. UniFFI leaves out the methods a trait gets from the one it extends, so exporting the trait would give Kotlin no `find`. It also [spawns `mark`](#user-changes), which is a command.

## Calls

The core exposes three call shapes. Each platform's view models turn them into state on the UI thread.

| Shape | Example | Use for | If the caller stops waiting |
| --- | --- | --- | --- |
| Read | `library().find(query, limit)`, `library().cached(query, limit)` | Data for a page. See [caching](#caching) | It stops |
| Wait | `library().wait_for_change(since)`, `request.approved()` | Returns once something has happened: that data [has changed](#live-changes), or a [Quick Connect](#signing-in) code was approved | It stops |
| Command | `accounts().sign_out(id)` | Something the user asked for; returns once the server has accepted it, or with the `Error` | It still finishes |

- **Pulled, not pushed.** UIs await each call. The core never calls into platform code from its own threads, except through the `PlayerBackend` and `SecretStore` traits.
- **Coarse.** Never one call per item. A page makes a few general calls, one per list it shows.

### Calls that stop

Leaving a page drops the calls it is waiting for. A dropped call stops at the `.await` it has reached; code between two `.await`s always runs to the end.

- **Reads and waits stop.** Nothing is needed for this: it is what a plain async function does.
- **Commands finish.** Otherwise pressing a button and leaving at once would lose the press. A command spawns its whole job, and tokio keeps a spawned task running when nobody waits for it:

```rust
async fn sign_out(&self, id: String) -> Result<(), Error> {
    let accounts = self.accounts.clone();
    // Spawned, so it finishes even if the caller stops waiting
    self.runtime.spawn(async move { accounts.sign_out(&id).await }).await?
}
```

Since a call can stop at any `.await`, the state must be valid at every one:

- **Memory changes in one step,** after the waiting is done. A standard lock held across an `.await` does not compile, because the core's futures must be `Send`.
- **Several database changes go in one transaction,** so they all happen or none do, even if the system kills the app.
- **Clean-up is a guard's `Drop`,** never a line after the `.await`, which a stopped call does not reach.
- **A command killed with the app** leaves the server right and the stored copy [out of date](#caching), so the next launch corrects it.

A test helper, `stop_everywhere`, stops a call at its first `.await`, then its second, and so on, and checks the state each time. Every command is tested with it.

## Runtime and threads

Network calls use `await` and hold no thread while waiting. Rust ships no event loop to resume them, so the core brings one: a tokio runtime, created by the `Client`. The async workers below *are* that event loop. Each app creates one `Client` at launch and keeps it for the life of the process; tests create their own.

| Threads | Count | For |
| --- | --- | --- |
| Async workers | 2 | Network requests and reading their responses, the server WebSocket, commands |
| Blocking pool | at most 2 | SQLite, and `SecretStore` calls, so a slow keychain never holds up SQLite or an async worker |

- Two workers, not one, so parsing a large response never delays a button press; no more, to stay light on the TV.
- **Only the edges and commands use the runtime.** `jellyfin`, `store`, the `SecretStore` calls and commands are given its `Handle`. Everything between them is plain async code that runs on whichever thread awaits it, so callers need no tokio of their own.

| Work | Uses |
| --- | --- |
| A network request, a session's WebSocket | `spawn` inside `tokio-util`'s `AbortOnDropHandle`, which stops it when dropped |
| A command | `spawn` alone, which lets it finish |
| SQLite, `SecretStore` | `spawn_blocking` |

- **Code between the edges never uses tokio's timers or `tokio::spawn`.** It may run on a Kotlin thread, where they panic.
- **The desktop shares the runtime** through `client.runtime()`, which is not exported to Kotlin.
- Shared state sits behind short locks, never held across an `.await`.
- mpv's and ExoPlayer's own decoding threads are outside this budget.

## Errors

The core returns one error enum. **A kind exists only if the screen shows something different for it.** UIs turn the kind into the message the user reads; the core never returns those sentences.

| Kind | What the user sees |
| --- | --- |
| `Unreachable` | The server cannot be reached or did not answer in time, with a retry button |
| `Unauthorized` | Sign-in. On the sign-in screen itself: wrong username or password |
| `UntrustedCertificate` | [A warning](#certificates-and-plain-http), with the choice to accept the certificate |
| `NotFound` | The item is no longer available. When adding a server: no Jellyfin server at this address |
| `Unplayable` | The video cannot be played, not even transcoded |
| `OutdatedServer` | When adding a server: please update your Jellyfin server |
| `Forbidden` | The server does not allow this, for example when an admin has turned off [log uploads](#sending-logs) |
| `Server` | The server had a problem, with a retry button |
| `Internal` | Something went wrong in the app, including its own storage, with a way to [send the logs](#sending-logs) |

```rust
#[derive(Debug, thiserror::Error)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Error), uniffi(name = "CoreError"))]
pub enum Error {
    #[error("server unreachable: {detail}")]      Unreachable { detail: String },
    #[error("not signed in: {detail}")]           Unauthorized { detail: String },
    #[error("certificate not trusted: {detail}")] UntrustedCertificate { address: String, fingerprint: String, changed: bool, detail: String },
    #[error("not found: {detail}")]               NotFound { detail: String },
    #[error("cannot be played: {detail}")]        Unplayable { detail: String },
    #[error("server too old: {detail}")]          OutdatedServer { detail: String },
    #[error("not allowed: {detail}")]             Forbidden { detail: String },
    #[error("server error: {detail}")]            Server { detail: String },
    #[error("internal error: {detail}")]          Internal { detail: String },
}

impl Error {
    pub fn detail(&self) -> &str;   // any kind's detail, without matching
}
```

- **An enum, crossing by value.** UniFFI accepts only enums as errors that cross by value. In Kotlin it becomes `CoreException`, a sealed class with one subclass per kind. Each platform turns a kind into text in one `when` or `match`, which stops compiling when a kind is added.
- **`detail`** is the technical cause, for the error popup's "More details" button: when Jellyfin answered, its HTTP status and the error message in its response; otherwise the underlying cause, such as a refused connection, a DNS or TLS failure, or a SQLite error. Shown as is, in English, and not translated.
- **Reading `detail` without matching:** Rust code calls `Error::detail()`. `ephyra-ffi-kotlin` adds one Kotlin extension property, `CoreException.detail`.
- **No secrets in `detail`,** by the same rules as [in the logs](#secrets).
- **Logged too.** The core logs every error it returns, with its detail.
- Release builds use `panic = "abort"`.

### Retries

**The core repeats a request, once, only if it could not connect.** The server never saw that request, so repeating it is safe for commands too. The second attempt goes to whichever of the server's [addresses](#servers-and-addresses) answers.

A request that connected and then timed out or was cut off may have been carried out. It is not repeated: it returns `Unreachable`, and the UI's retry button calls the same method again. The exception is the [final stop report](#user-changes) of a playback, which can safely arrive twice.

## Servers and sign-in

The UIs draw the screens; each platform supplies `SecretStore`, its [`Device`](#device-id), and a call to [`reconnect()`](#client-and-session) after a gap.

### Servers and addresses

A server is its Jellyfin server id, its name, and its addresses, such as a home address and a public one. Sign-in and settings belong to the server id, so they hold whichever address is in use. The core supports Jellyfin 10.10 and newer.

- **Adding a server:** picked from automatic discovery on the local network (Jellyfin's UDP broadcast), or typed. For a typed address the core fills in a missing scheme and port, then reads the server's public info for its id, name and version. A server older than 10.10 is refused with `OutdatedServer`; versions are compared as numbers, so 10.9 is older than 10.10. An address whose id is already known is added to that server.
- **Choosing an address:** the core asks every address at once for its server id, and uses the first that answers with the right one. It does this before a session's first request, when it can no longer connect, and on `reconnect()`. Requests made meanwhile share one search.
- **The token is sent only after that check,** since a home address can be a different machine on another network. This prevents accidents, not a deliberate attack; only HTTPS prevents that.
- **If no address works,** calls return `UntrustedCertificate` if one was refused for its certificate, otherwise `Unreachable`.
- **Switching while playing:** the current stream carries on. If it breaks, playback [loads it again](#when-playback-fails) from the new address, at the same position.

### Signing in

| Method | How | Offered |
| --- | --- | --- |
| Quick Connect | The app shows a code, approved on a device already signed in | First on TV; hidden if the server has it turned off |
| Username and password | A form, with the server's public users to pick from. The list can be empty, so a name can always be typed | First on mobile and desktop; fallback on TV |

```rust
let accounts = client.accounts();

let options = accounts.sign_in_options(server.id).await?;   // Quick Connect on or off, and the public users with their pictures

let account = accounts.sign_in(server.id, username, password).await?;

let request = accounts.quick_connect(server.id).await?;
show(request.code());
let account = request.approved().await?;                    // waits for the approval, then signs in
```

- Several servers, and several users per server. Each (server, user) pair is one account with its own access token in `SecretStore`. Signing in to it again replaces its token.
- **Remembered accounts:** after a sign-in the core keeps the user (id, name, server, picture) in SQLite and their access token in `SecretStore`. The password is never stored. The account stays until that user signs out. The picture is an [`Image`](#image-urls), updated each time the account is opened.
- **Nothing is saved until the server accepts.** Then the account is saved first and its token second. Signing out goes the other way: the token, the stored answers, then the account, so neither remains without its account.
- **Launch:** the app always opens the user selection screen. The core does not remember the last used user. The screen lists the users signed in on each server; picking one opens their `Session` with the saved token, with no password and no server check first. A revoked token fails with `Unauthorized`, and the UI shows sign-in.
- **Sign-out:** `accounts().sign_out(id)`, for any remembered account, open or not. If its session is open, the app closes it first, so a page still loading is not stored afterwards. The core then deletes the token, that user's [stored answers](#storage) and the account, and tells the server to end that sign-in. It succeeds even if the server cannot be reached; the server then keeps the old sign-in until that user signs in on this device again, or an administrator removes the device.

### Device id

Jellyfin asks every client for a device id and name, and lists them on its Devices page. The platform passes them to the `Client` as `Device { id, name }`:

| Platform | Id | Name |
| --- | --- | --- |
| [Android](../android-shared/structure.md#storage) | `ANDROID_ID`, as in Jellyfin's own Kotlin SDK | The one in Android's settings, or the maker and model |
| [Desktop](../desktop-ui/structure.md#platform-duties) | Random, made on first start and saved | The computer's name |

- **One id for every account on the device.** Jellyfin keeps one sign-in per user and device id, so signing in again replaces the old one and leaves nothing behind.
- **This needs a recent server.** Jellyfin 10.8 keeps one sign-in per device id whoever the user is, so a second user would sign out the first.

### Certificates and plain HTTP

- HTTPS uses the operating system's trusted certificates, then the certificate saved for that address, if any.
- **Self-signed certificates:** the core returns `UntrustedCertificate` with the fingerprint, and the UI shows a warning. If the user accepts, the UI calls `servers().trust(address, fingerprint)`, and the core saves that one certificate for that address. If it later changes, `changed` is true and the UI shows a stronger warning; trust never carries over to a new certificate.
- **Every connection honours the saved certificate,** including the ones that do not go through the core. The platforms set it on theirs: [ExoPlayer and Coil](../android-shared/structure.md#network), [QML images](../desktop-ui/structure.md#images), [mpv](../desktop-player/structure.md#mpv).
- **`servers().trusts(address, fingerprint)`** says whether the user accepted a certificate for an address. It answers from memory, so a platform can ask it during a connection.
- Plain HTTP is allowed, for home networks.

## Server data

The server is the source of truth.

### Asking for items

A page says what it wants with a `Query`, which knows nothing about HTTP, and how many items it wants with a `limit`:

```rust
let movies = session.library().find(Query::Items(filter), 100).await?;    // Vec<Item>
```

```rust
pub enum Query {
    Items(Filter),
    ContinueWatching,
    NextUp,
}

pub struct Filter {
    pub kinds: Vec<Kind>,         // Movie, Series, Season, Episode. Empty means any
    pub parent: Option<ItemId>,   // only what is inside this series, season or library
    pub favorite: Option<bool>,
    pub watched: Option<bool>,
    pub search: Option<String>,
    pub sort: Sort,
}
```

Seasons and episodes are asked for with their parent. Sorted by name, they come in the right order, with the specials first:

```rust
Filter { kinds: vec![Kind::Season], parent: Some(series.id), ..Filter::default() }
Filter { kinds: vec![Kind::Episode], parent: Some(season.id), ..Filter::default() }
```

#### Items and details

An `Item` is what a list shows. `Details` is what an item's own page shows, and contains the `Item`:

```rust
pub struct Item {
    pub id: ItemId,
    pub kind: Kind,
    pub name: String,
    pub overview: Option<String>,
    pub year: Option<u32>,
    pub length_ms: Option<u64>,
    pub poster: Option<Image>,      // the series' poster if it has none

    pub series: Option<String>,     // for "Harbor Street, S2 E4"
    pub season: Option<u32>,
    pub episode: Option<u32>,

    pub watched: bool,
    pub unwatched: Option<u32>,     // episodes left in a series or season
    pub favorite: bool,
    pub position_ms: u64,
}

pub struct Details {
    pub item: Item,
    pub genres: Vec<String>,
    pub people: Vec<Person>,
}
```

- **Two types, because Jellyfin leaves things out of lists,** such as genres and cast. With one type, a page could not tell "none" from "not asked for".
- **A field is added when a page needs it,** to `Item` only if lists show it.

#### Big lists

A big list grows from its start: the first 100 items, then the first 200, then 400, as the user scrolls. The UIs do this with `limit`: Android in [`GrowingList`](../android-shared/structure.md#big-lists), the desktop in [`MediaList`](../desktop-ui/structure.md#big-lists).

- **Not in separate parts.** If something is marked between loading items 1 to 100 and 101 to 200, everything after it moves by one place, so an item goes missing or shows twice.
- **A list as long as its `limit` may have more.** A shorter one is complete.

#### Requests

`jellyfin` implements `Library` by turning each call into one request, and the JSON it gets back into the core's own types. It stores nothing.

| Call | Request |
| --- | --- |
| `find(Query::Items(filter), limit)` | `GET /Items`, with the filter after the `?` |
| `find(Query::ContinueWatching, limit)` | `GET /UserItems/Resume` |
| `find(Query::NextUp, limit)` | `GET /Shows/NextUp` |
| `details(id)` | `GET /Items/{id}` |
| `mark(id, Mark::Watched(on))` | `POST` or `DELETE /UserPlayedItems/{id}` |
| `mark(id, Mark::Favorite(on))` | `POST` or `DELETE /UserFavoriteItems/{id}` |

```rust
fn request(query: &Query, limit: u32) -> (&'static str, Params) {
    let params = Params {
        limit: Some(limit),
        fields: Some("Overview"),
        ..Params::default()
    };

    match query {
        Query::Items(filter) => ("/Items", params.with(filter)),
        Query::ContinueWatching => ("/UserItems/Resume", Params { media_types: Some("Video"), ..params }),
        Query::NextUp => ("/Shows/NextUp", params),
    }
}
```

- **`Params` is private to `jellyfin`.** It holds Jellyfin's names for the filters. `reqwest` writes it into the address and leaves out what is not set.
- **A new page is usually a new `Filter`.** A list that Jellyfin serves from another address is a new `Query` variant and one line in `request`.
- **The order is always sent.** Without one, Jellyfin 10.10 returns items in no clear order.
- **Continue watching asks for videos only.** Otherwise Jellyfin 12.4 also returns whole series and seasons.

### Caching

The core stores every answer the server gives, so a page can show the stored one at once and the new one after it. Every rule about cached data lives in the core: what is stored, when it is out of date, and what a change affects.

```text
pages  →  Cached  →  Cache       stores, and never asks the server
                  →  Library     asks the server, and never stores (jellyfin)
```

`Cached` is a [decorator](../code-guide.md#decorators): it takes any `Library` and adds the cache, which makes it a `CachedLibrary`.

```rust
pub struct Cached {
    library: Arc<dyn Library>,
    cache: Arc<Cache>,
}

#[async_trait]
impl Library for Cached {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let key = List { query, limit };

        if let Some(items) = self.cache.fresh(&key).await {
            return Ok(items);
        }

        let version = self.cache.version();
        let items = self.library.find(query, limit).await?;
        self.cache.put(&key, &items, version).await;
        Ok(items)
    }

    async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
        self.library.mark(id, mark).await?;
        self.cache.invalidate();
        Ok(())
    }

    // details is written like find, with the id as its key
}
```

What pages get from it:

| Call | Returns |
| --- | --- |
| `cached(query, limit)`, `cached_details(id)` | The stored answer, or nothing. Never asks the server |
| `find(query, limit)`, `details(id)` | The server's answer, which the core also stores. If the stored copy is less than 30 seconds old (provisional) and not out of date, that copy, without asking the server |

- **Plain calls, no observer.** Each platform combines them in its own idiom: a `Flow` in [Kotlin](../android-shared/structure.md#core-library), a `Feed` on the [desktop](../desktop-ui/structure.md#loading-data).
- **One cache for lists and details.** A small trait, `Key`, says what is stored under what: a `Vec<Item>` under a `List` (a query and its limit), `Details` under an `ItemId`.
- **Kept in a [`Storage`](#storage),** which survives a restart, so the first page after a cold start has data to show.
- **Kept per user,** and deleted when that user [signs out](#signing-in).
- **Any change makes every stored answer out of date.** `invalidate()` does this, for the user's own [marks](#user-changes), a change the server reports over the WebSocket (`UserDataChanged`, `LibraryChanged`), and each time the WebSocket connects again, since changes reported during the gap are lost. The core never works out which pages a change affects. Only the pages on screen are asked for again; the others wait until they are opened.
- **`invalidate()` is a method of `Cache`,** not of either library trait, so a page cannot call it. `Cached` calls it after a mark. The WebSocket does not know the cache: `client` gives it a function to call when something changed, and that function is `invalidate()`.
- **Out of date does not mean deleted.** A page still shows its stored copy first, then the server's answer.
- **After a restart everything stored is out of date,** so this is kept in memory only.

#### Storage

Where stored answers are kept is an interface, so it can be swapped in the wiring. It holds text under a name, and knows nothing about media or about what is out of date; those rules are written once, on top of it, in `Cache`.

```rust
#[async_trait]
pub trait Storage: Send + Sync {
    async fn get(&self, key: &str) -> Option<String>;
    async fn put(&self, key: &str, value: &str);
    async fn clear(&self);
}
```

| Implementation | Keeps data |
| --- | --- |
| SQLite | On disk. The default |
| Memory | Until the app closes. Used in tests |
| `Stacked` | In a list of other storages. Reads ask each in order and fill the ones before the first that answers; writes go to all of them |

```rust
Stacked(vec![memory, sqlite])   // fastest first
```

- **One storage per account.** It sees only that account's answers, so `clear()` deletes those and no others. `client` gives the function that creates one to the session and to `account`, which can then clear the answers of a user whose session is not open.
- **Each storage limits its own size** and removes its oldest pages. The limits are set after measuring.
- **A storage that fails acts as if it were empty.** It logs the error, and the page comes from the server.
- **`Cache` turns values into text and back,** as JSON. A stored copy it cannot read acts as if it were missing.
- **SQLite alone comes first.** Memory goes in front of it only if a measurement on the TV shows SQLite is too slow.

### Live changes

The cache counts changes with one counter, tokio's `watch`; `invalidate()` adds one to it, which also wakes the open pages. `version()` returns the count, and `wait_for_change(since)` waits until it is higher. An open page then reads again, so a feed is one loop:

```text
repeat:  version() → cached(query, limit) → find(query, limit) → wait_for_change(since that version)
```

The user's own changes and changes from other devices reach a page the same way.

- **Out of date means the count has moved on** since the server was asked. The cache remembers that count for each stored answer, so an answer needs no version of its own.
- **Waiting holds no thread.**
- **The count is read first,** by the loop and by the cache, so a change while a page is loading makes `wait_for_change` return at once and is never missed.
- **Storing an answer is not a change,** so two pages showing the same list cannot wake each other forever.
- **An error ends the feed.** The page keeps what it shows; retrying is a reload.
- **Only the visible page listens.** Hiding a page stops its feeds; showing it loads again.

### User changes

```rust
session.library().mark(item.id, Mark::Watched(true)).await?;    // or Mark::Favorite(true)
```

- **A [command](#calls-that-stop):** it finishes even if the page closes, because `client::Library` spawns it:

```rust
pub async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
    let library = self.inner.clone();
    self.runtime.spawn(async move { library.mark(id, mark).await }).await?
}
```

- **Accepted:** every stored answer is out of date, so the open pages ask again and show the mark. Lists the server works out from it, such as Continue watching and Next up, follow in the same way.
- **Rejected or unreachable:** nothing changes, and the call returns the `Error`. No offline queue.
- **Showing a mark before the server answers** can be added later as a decorator around `CachedLibrary`, without changing the pages or the platforms.
- **Playback position:** a failed progress report is replaced by the next one; the final stop report is retried, so the resume point is not lost.

## Image URLs

The core builds image URLs; the platforms download, cache and draw them. Image bytes never pass through the core.

```rust
client.images().url(&account.picture, width).await?     // works signed out
session.images().url(&item.poster, width).await?        // the same, from a session
```

- **Items and accounts carry an `Image`, not a URL.** It holds which picture it is, the id of its server, and its tag, a fingerprint that changes when the picture changes. It never holds the server's address, which can [change](#servers-and-addresses).
- **Two ways to the same `Images`.** `client.images()` and `session.images()` return the same type and make the same URLs, so code that holds only one of the two can use it.
- **It works without a session,** because the `Image` says which server it is on. The user selection screen shows pictures the same way as every other page. Only `jellyfin` fills in the server, so pages never deal with it.
- **The platform caches by `Image` and width.** Pictures of two servers never mix, a changed picture gets a new entry, and moving to another address keeps every picture already downloaded.
- **The URL is built only for a picture that is not cached yet,** off the UI thread, with the address in use at that moment. If there is none yet, the call waits until one is found.
- **Requested at drawn size.** Each URL asks Jellyfin's image API for the exact pixel size and format the UI draws (for example `maxWidth=300&format=webp`), so the server resizes and the app downloads small files. It needs no token.

## Playback

The core decides what to play and keeps the server informed; the platform's player opens a URL and reports events. Play, pause and seek go straight from the UI to the player, so the core only hears about them.

```rust
let playback = session.play(item.id, player, Config::default()).await?;   // returns playback::Session

playback.select(tracks);          // other audio or subtitles
playback.stop().await?;           // when the user leaves
playback.finished().await?;       // waits for the end, or the error
```

`Config` holds what is optional: where to start (the resume point by default), which version of the item, and which tracks.

### The player

```rust
/// Implemented in Kotlin (Media3, through UniFFI) and in ephyra-player (mpv, directly in Rust).
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait PlayerBackend: Send + Sync {
    fn capabilities(&self) -> Capabilities;
    fn load(&self, stream: Stream, start_ms: u64, events: Arc<EventSender>);
    fn select(&self, tracks: Tracks);
    fn stop(&self);
}

pub enum Event {
    Playing,
    Paused,
    Position { ms: u64 },
    Ended,
    Failed { detail: String },   // the detail is only for the log
}
```

- **Only what the core calls is in the interface.** The player's own type also has play, pause and seek, for the UI.
- **`capabilities()` is asked before each playback,** because they can change, for example when a TV is connected to a sound system.
- **`load` opens a stream and starts playing,** replacing the one before. `Stream` holds everything the player needs: the URL, its headers, and the audio and subtitles to start with. `select` is only for changing them during playback.
- **Each `load` gets its own `EventSender`.** The player reports with `events.send(Event::Ended)`, which only queues. A late event from an old stream is recognised and ignored.
- **Failures are events,** never errors from `load`: they can come an hour later.
- **Methods return at once** and may be called from any thread.
- **`Position` is sent at most once a second,** and at once after a jump, so the core always knows where to continue. Seek bars read the position from the player.
- In Kotlin these types are called `PlaybackSession`, `PlaybackStream`, `PlaybackConfig`, `PlaybackTracks`, `PlayerEvent`, `PlayerEventSender` and `PlayerCapabilities`.

### Choosing a stream

The core sends the server a device profile, built from the player's capabilities, with a PlaybackInfo request. There are two ways to play:

| Way | What the player opens |
| --- | --- |
| Direct play | The original file. Always used when the server says the device can play it |
| Transcoding | A link the server gives, to a version it converts during playback. The server decides how much to convert: often only the sound, with the video copied |

- **Every request names the version and the audio track.** Otherwise Jellyfin 12.4 can offer direct play for a file whose sound the device cannot play. If the default audio track is not known yet, the core asks once to learn it and again to name it.
- **Tracks** start as the ones the server marked as default, from the user's account preferences. Selecting another one switches inside the current stream when possible, otherwise the core loads a new stream at the same position.
- **The token goes in a header,** [never in the URL](#secrets). The links the server gives contain it, so the core removes it from them.

### When playback fails

When a stream fails, or ends well before the item's length, the core looks at whether it played at all:

- **It played:** the device can play it, so the core loads the same `Method` again from that position.
- **It never got going:** the core tries the next `Method`. When none is left, the error is `Unplayable`.

`Method` is how the video is played, in the order they are tried: `Direct`, `Transcoded`, then `FullyTranscoded` (video and audio both converted, nothing copied).

- **"Played"** means it moved more than 10 seconds (provisional) from where it started.
- **Each attempt asks the server for a stream again,** on an [address](#servers-and-addresses) that answers. If none does, the error is `Unreachable`.
- **Ending too early** is how mpv reports a lost connection, so it is handled like a failure. But a stream that ends without having played is at its real end, because the listed length can be wrong.
- **Full transcoding comes last** because it is heavy for the server. It is needed when the device wrongly claims to support the video: normal transcoding would copy that video, and fail again.

### Reporting to the server

The core reports the start, the progress and the stop, so the user can resume on any device.

- **One report at a time, always the latest.** Progress is reported every 10 seconds (provisional), and at once on pause and resume. A position that is newer replaces one still waiting to be sent.
- **Nothing is reported after the stop.** A progress report that arrives after it moves the resume point back.
- **The stop is always reported:** it is a [command](#calls-that-stop), sent also when the page closes without calling `stop()`, and [retried](#retries). It also ends the server's transcoding.
- **If the app is killed,** the last progress report is the resume point.

### Components

| Component | Its one job |
| --- | --- |
| `Session` | Coordinates one playback. Takes calls and events one at a time, a stop first |
| `Streams` | Asks the server for a stream |
| `Reporter` | Decides when to report, and in what order |
| `Reports` | Sends one report |

### Playback info overlay

A plain text overlay the user can open during playback.

| Shows | Known by |
| --- | --- |
| Direct play or transcoding, with the server's reasons for transcoding | Core |
| Decoder in use, dropped frames | Player |

### Planned for later

- **Transcoding warning:** a pop-up, which the user can turn on or off, that says when the server is transcoding a video and why. The core already knows both, for the [overlay](#playback-info-overlay). To decide then: whether it only informs, or asks before playback starts. Asking means `play` must report its choice of stream before loading it.

## Logging

All logs go through `tracing`, the standard Rust logging library. Every Rust crate logs with `tracing`'s macros; Kotlin, Qt and the players are bridged into it, so one log holds the whole app's timeline. The bridges are in their components' docs.

```text
tracing → File
        → Terminal or Logcat (development builds)
```

- **No logging interface of our own.** `tracing` writes to anything that implements Rust's standard `Write`, and can write to two places at once. `File` is the only destination we write ourselves.
- **Two files of at most 500 KB:** `ephyra.log`, and `ephyra.old.log` with what came before it. A full file replaces the old one. Together they fit in one [upload](#sending-logs).
- **Each line is written at once,** on the thread that logs it, so a crash loses nothing and there is nothing to wait for. If a TV's storage proves too slow for this, a background thread is added as a decorator around `File`.
- **Set up once, at launch, before the `Client` is created,** with `log::start(folder, config)` (`startLog` in Kotlin), so a problem while creating the `Client` is logged too. `config` can add a second place to write to: the terminal or Logcat, in development builds.
- **Bridges** call `log::write(level, target, message)`.
- **Level:** `info` in release builds. The players' more detailed messages are never passed on, since they can contain request headers.

### Secrets

Secrets never become text, so there is nothing to strip from the logs.

- **Tagged:** access tokens, passwords and Quick Connect secrets are held as a `SecretString`, from the `secrecy` library. It prints as `[REDACTED]`, and the value can only be read by calling `expose_secret()`.
- **Never in a link:** the token is always sent as a header, for requests, streams and the WebSocket. The core removes it from links the server gives.
- **Quick Connect** has to send its secret in a link, so the core logs and returns its errors without the link (`without_url()`).
- **A stream's headers are never logged,** only its URL. The tag does not reach Kotlin, so this rule holds there too.

### Crashes

A crash is written to the normal log; there is no separate crash file.

- **Rust:** a panic hook logs the panic and its location before the app aborts.
- **Kotlin:** the [uncaught exception handler](../android-shared/structure.md#logging) logs the exception.
- **Not covered:** crashes inside native libraries, such as mpv.

### Sending logs

A "Send logs" button calls `session.send_logs()`, which uploads both files to the user's own Jellyfin server (`POST /ClientLog/Document`). On a TV there is no other easy way to get a file off the device.

- **Any signed-in user can send; only an admin can read them,** in Jellyfin's dashboard.
- **At most 1 MB,** or Jellyfin refuses the upload.
- **An admin can turn uploads off.** The error is then `Forbidden`.
- **It needs a sign-in.** After a sign-in problem, the log can be sent once signed in, since the earlier lines are still there.

## Where data lives

| What | Lives in |
| --- | --- |
| Servers (addresses, trusted certificates) and remembered accounts | `ephyra.db`, SQLite, owned by the core |
| Stored answers, per user | `cache.db`, SQLite, owned by the core |
| Logs | `ephyra.log` and `ephyra.old.log`, written by the core |
| App settings | With whoever uses them. So far that is the platforms: DataStore on Android, `QSettings` on desktop |
| [Device id](#device-id) | Android: given by the system. Desktop: `QSettings` |
| Access token | Behind the `SecretStore` trait: the core asks, the platform stores |
| Playback preferences: audio and subtitle language, subtitle mode, remembering track choices | The user's Jellyfin account, on the server |

- **`cache.db` is never migrated.** If its version is not the expected one, or the file is broken, the core deletes it and starts empty. Only `ephyra.db` has migrations.
- **A setting the core needs is passed to it as an argument.** The core has no settings component.
- **Playback preferences** are read and changed through `session.preferences()`. Jellyfin resets every field missing from a save, so the core reads the account's whole configuration, changes only its own fields, and sends all of it back.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Two facades: `Client` (app-wide, works signed out) and `Session` (one signed-in user) | A user switch cannot leak one user's data into another's screens or write to the wrong account | UIs handle having no session, and must close the one they opened; signing in takes two calls |
| A small tokio runtime of its own (2 workers, up to 2 blocking threads) | Same behaviour in every app and in tests; Kotlin and Qt need no runtime of their own; a fixed, small thread count on the TV | Each command must be spawned, or leaving a page can lose it; code between the edges cannot use tokio's timers |
| UniFFI annotations in the core, behind the `uniffi` feature | Each type defined once; Kotlin bindings generated from it; the desktop builds the core without UniFFI | The public API is limited to what UniFFI can express; `cfg_attr` noise; the core is built two ways and CI tests both, plus the Kotlin bindings |
| Cache in the core, read with a plain call, kept behind a `Storage` interface | Cache rules written once, whatever keeps the data; a cold start shows data before the server answers; no observers cross into Kotlin | A cached page is still copied from Rust to Kotlin; a new cache format empties the cache once |
| Asking the server and storing are separate, joined by `Cached` | Each does one job and is tested alone; the cache can hold anything | `client::Library` repeats seven short methods for Kotlin |
| A big list grows from its start instead of loading in parts | No missing or repeated items, no parts to join, and one kind of call | Scrolling to the end of 2,000 films loads about 2.5 times as much data; a change after scrolling far asks for the whole loaded list again |
| Marks show once the server accepts them | Pages only ever show what the server said; nothing to undo | A short delay after a press, until a decorator is added |
| Any change makes every stored answer out of date | No rules for which answers a change affects, and none to get wrong | After a change, each list on screen is asked for again, and twice for the user's own marks, since Jellyfin reports those back too |
| Pages wait for changes with a plain call and a version number | One mechanism for the user's changes and other devices; works for lists and items; no observer crosses into Kotlin | Each open list or item keeps one call waiting |
| One error kind per different message on screen | UIs handle nine kinds; the cause stays readable in `detail` | A new kind of message needs a new kind of error |
| A request is repeated only if connecting failed | A command never acts twice | A request cut off halfway is left to the user to retry |
| Items and accounts carry an `Image` with its server's id, not a URL | Changing address keeps every cached picture, and stored answers keep working; pictures show before sign-in, and each platform sets up image loading once | One call to the core per picture downloaded; every `Image` repeats the server's id |
| Direct play first, transcoding when the server or the player says no | Original quality and almost no server work; most playback failures recover by themselves | A file the player wrongly accepts takes a failed attempt before it plays |
| After a failure, the core only asks whether the stream played at all | No list of each player's errors, and nothing to remember between attempts | A connection lost just as a video opens can start transcoding for nothing; a missing file and an unsupported format show the same message |
| `PlayerBackend` holds only what the core calls | Pause and seek react at once; a small interface to implement twice | Remote control from another device would need its own interface |
| No offline queue | No sync conflicts | Changes made without a connection fail |
| Playback preferences from the user's Jellyfin account | The server picks default tracks; same behaviour on every device and in Jellyfin's own clients; no local copy to sync | No per-device preferences (a local override can be added later) |
| All of a server's addresses asked at once; the first to answer wins | One sign-in works at home and away; one rule, with no order or history to keep; the id check costs no extra request | At home the public address can win by chance, and is used until the next `reconnect()` |
| One device id for every account on a device | Signing in again replaces the old sign-in; the same id works for Quick Connect, where the user is not known beforehand | Servers older than 10.10 are not supported |
| Self-signed certificates trusted one at a time, after a warning | Home servers work without a public certificate; a changed certificate is noticed | Core, OkHttp, Qt and mpv must each be given the saved certificate |
| `tracing` for all logs, with Kotlin, Qt and the players bridged into it | An established library instead of our own; one timeline across languages | Four small bridges |
| Each log line written at once, with no background thread | A crash loses nothing; no waiting and no dropped lines | Logging waits on the disk, which is still to be measured on a TV |
| Secrets tagged, and never put in a link | No searching through log text; no list of tokens to keep up to date | No safety net: a secret that becomes text some other way is not caught |
| Stored answers in their own database file | No migrations for the cache; a broken cache repairs itself | Two files; signing out deletes from both |
| Settings kept by whoever uses them | No settings component or API in the core | The same setting on Android and desktop is stored twice, once by each |
