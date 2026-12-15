# Jellyfin client: code structure and conventions

*Dec 15, 2026*

## Purpose and ground rules

This doc turns the [Jellyfin client architecture](architecture.md) into a repo layout and working rules: where code goes and which way dependencies point. The coding rules for each component are in a separate conventions doc, linked at the end. Where this doc and the architecture doc disagree, the architecture doc wins and this one gets fixed.

- **Rust does everything it reasonably can:** API, cache, playback decisions, progress, image URLs, settings, and desktop screen logic. Kotlin and C++ draw screens, play video and reach OS services.
- **C++ stays thin:** the app entry point, and the desktop glue that sets up the native video window. If a C++ or QML file makes a decision about Jellyfin data, that decision belongs in Rust.
- **Speed rules are code rules:** the budgets in the architecture doc are checked by benchmarks, and the performance rules in the conventions doc are review blockers, not suggestions.
- **Community standards by default:** each language uses its mainstream formatter, linter and naming guide. Every departure is listed in the conventions doc with its reason.

`jf` is a placeholder for the app's name in crate, package and module names. Rename it once, everywhere, when the app has a name.

## Repository layout

One monorepo with three build roots: `core/` (Cargo), `android/` (Gradle) and `desktop/` (CMake). Each root builds on its own, and CI builds all three.

```text
jf/
├─ core/                          Cargo workspace, one Cargo.lock
│  ├─ Cargo.toml                  workspace lints and release profile
│  ├─ rust-toolchain.toml         pinned stable toolchain
│  ├─ deny.toml                   cargo-deny: licenses, advisories, bans
│  ├─ crates/
│  │  ├─ jf-core/                 the core: no UI, no FFI types
│  │  │  └─ src/
│  │  │     ├─ lib.rs             Client: the one entry point
│  │  │     ├─ runtime.rs         Tokio runtime, DB thread, shutdown
│  │  │     ├─ api/               HTTP client, endpoints, auth header
│  │  │     ├─ store/             SQLite schema, migrations, queries
│  │  │     ├─ domain/            records the apps see (ItemSummary, HomeRow, ...)
│  │  │     ├─ session/           servers, sign-in, Quick Connect, current user
│  │  │     ├─ library/           home, library paging, details, search
│  │  │     ├─ playback/          device profile, PlaybackInfo, stream plan, progress
│  │  │     ├─ images/            sized image URLs
│  │  │     └─ settings/          user settings shared by all apps
│  │  ├─ jf-api-models/           generated OpenAPI models, trimmed
│  │  ├─ jf-ffi-kotlin/           UniFFI facade, builds libjf.so for Android
│  │  ├─ jf-ffi-qt/               desktop bridge: CXX-Qt screen QObjects, drives mpv
│  │  ├─ jf-cli/                  command-line tool to exercise the core
│  │  └─ jf-test-support/         fake server, recorded responses, fixtures
│  └─ benches/                    criterion: JSON parsing, FFI round trip
├─ android/                       one Gradle build
│  ├─ settings.gradle.kts
│  ├─ gradle/libs.versions.toml   version catalog
│  ├─ build-logic/                convention plugins
│  ├─ shared/                     Android library used by both apps
│  ├─ app-tv/                     Views + Media3
│  ├─ app-phone/                  Compose + Media3
│  ├─ benchmark-tv/               Macrobenchmark + baseline profile
│  └─ benchmark-phone/
├─ desktop/                       CMake project, builds jf-ffi-qt through Corrosion
│  ├─ CMakeLists.txt
│  ├─ CMakePresets.json           debug and release presets per OS
│  ├─ src/                        desktop glue: main, native video window per OS
│  ├─ qml/                        QML modules, one folder per module
│  ├─ resources/                  icons, fonts
│  └─ tests/
├─ CLAUDE.md                      points coding agents to docs/ and .claude/skills/
├─ .claude/skills/                one skill per component, same names as docs/components/
│  ├─ rust-core/SKILL.md
│  ├─ android-shared-layer/SKILL.md
│  ├─ desktop-bridge/SKILL.md
│  ├─ desktop-glue/SKILL.md
│  ├─ android-tv-ui/SKILL.md
│  ├─ android-phone-ui/SKILL.md
│  └─ desktop-ui/SKILL.md
├─ docs/                          docs live next to the code they describe
│  ├─ architecture.md             high-level architecture
│  ├─ components/                 one doc per component, written before its code
│  │  ├─ rust-core.md
│  │  ├─ android-shared-layer.md
│  │  ├─ desktop-bridge.md
│  │  ├─ desktop-glue.md
│  │  ├─ android-tv-ui.md
│  │  ├─ android-phone-ui.md
│  │  └─ desktop-ui.md
│  ├─ conventions/                shared.md plus one file per component, same names
│  ├─ adr/                        decision records
│  └─ benchmarks/                 benchmark results per release
├─ tools/                         build the .so, regenerate models, bump versions
└─ .github/workflows/             CI
```

Each component has one doc in `docs/components/`, named after the component. It holds that component's structure: its modules and files, its public types, what it calls across boundaries, its threads and its test plan. The doc is written and reviewed before the component's code, the code follows it, and the doc is revised in the same pull request whenever the code changes its structure, so it always matches the code. The files in the repo are the ones kept current.

Each component also has an agent skill in `.claude/skills/<component>/SKILL.md`. A skill is short: it tells an agent working on that component's code to read the component's doc in `docs/components/` for structure and its file in `docs/conventions/` for rules, and it repeats the workflow every component follows. It points to those docs rather than copying them, so there is only one place to keep current.

The core stays one crate, as the architecture says. Generated models, the two FFI facades and the CLI are separate crates so `jf-core` never sees FFI types and generated code doesn't slow every rebuild.

Kotlin code is packaged by feature, not by layer. `<root>` is the app's reverse-domain package plus `.jf`.

| Module | Packages | Holds |
| --- | --- | --- |
| `:shared` | `<root>.core` | Generated UniFFI bindings and `CoreProvider`, which creates the one `Client` |
| `:shared` | `<root>.player` | Media3 wrapper that implements the core's `PlayerBackend` |
| `:shared` | `<root>.capabilities` | Decoder, HDR and audio passthrough probing |
| `:shared` | `<root>.presentation.<feature>` | ViewModels and immutable UI models for home, library, details, player |
| `:shared` | `<root>.images`, `<root>.secrets`, `<root>.logging` | Coil setup, Keystore token store, log bridge |
| `:app-tv` | `<root>.tv.<feature>`, `<root>.tv.focus` | Activities, Fragments, adapters, the focus helper, `TvGraph` |
| `:app-phone` | `<root>.phone.<feature>`, `<root>.phone.theme` | Composable screens, navigation, theme, `PhoneGraph` |

Desktop folders map one to one to build targets.

| Folder | Builds | Holds |
| --- | --- | --- |
| `desktop/src/` | the `jf-desktop` executable | `main.cpp` (QML engine, log handler), `platform/<os>/` (hooks that place mpv's layer and the QML layer, one folder per OS) |
| `desktop/qml/App/` | QML module `Jf.App` | `Main.qml`, navigation shell |
| `desktop/qml/Screens/` | QML module `Jf.Screens` | `HomeScreen.qml`, `LibraryScreen.qml`, `DetailsScreen.qml` |
| `desktop/qml/Components/` | QML module `Jf.Components` | `PosterCard.qml`, `HomeRow.qml`, focus and button styles |
| `desktop/qml/Player/` | QML module `Jf.Player` | `PlayerScreen.qml`, controls overlay |
| `desktop/qml/Theme/` | QML module `Jf.Theme` | `Theme.qml` singleton: colors, sizes, fonts |
| `core/crates/jf-ffi-qt/` | static library linked by CMake | Rust QObjects (`HomeModel`, `LibraryModel`, `PlayerController`), registered as the QML module Jf.Models |

## Module boundaries

Every dependency points down toward the core, and each box in the picture below is its own crate or Gradle module, so an import that goes the wrong way fails to compile instead of waiting for review.

```mermaid
%% Every dependency points down toward the core.
%% An arrow means "depends on". Each box is its own crate or Gradle module.
flowchart TD
    APPTV["<b>app-tv</b><br/>Views, RecyclerView"]
    APPPHONE["<b>app-phone</b><br/>Jetpack Compose"]
    QML["<b>desktop/qml</b><br/>Jf.App, Jf.Screens, Jf.Components, Jf.Player"]
    SHARED["<b>android :shared</b><br/>presentation, player, capabilities, images, secrets"]
    FFIQT["<b>jf-ffi-qt</b><br/>view models, libmpv"]
    SRC["<b>desktop/src</b><br/>main, OS hooks"]
    FFIKT["<b>jf-ffi-kotlin</b><br/>UniFFI facade, builds libjf.so"]
    CLI["<b>jf-cli</b><br/>dev tool"]
    CORE["<b>jf-core</b><br/>session, library, playback, images, settings, over api and store<br/>No UI, no FFI types, no platform code"]
    MODELS["<b>jf-api-models</b><br/>generated OpenAPI types"]

    APPTV --> SHARED
    APPPHONE --> SHARED
    SHARED --> FFIKT
    FFIKT --> CORE
    QML --> FFIQT
    QML --> SRC
    SRC --> FFIQT
    FFIQT --> CORE
    CLI --> CORE
    CORE --> MODELS
```

mpv is a leaf: `jf-ffi-qt` drives it through libmpv's client API after the desktop glue creates it, and it draws video into its own native layer under the QML window. It depends on nothing of ours.

| Module | May depend on | Must not depend on |
| --- | --- | --- |
| `jf-api-models` | serde | anything of ours |
| `jf-core` | `jf-api-models`, async, HTTP and SQLite crates | FFI crates, UniFFI or CXX-Qt, any UI or platform code |
| `jf-ffi-kotlin` | `jf-core`, UniFFI | `jf-ffi-qt`, `jf-api-models` types in its API |
| `jf-ffi-qt` | `jf-core`, CXX-Qt, libmpv | `jf-ffi-kotlin` |
| `jf-cli` | `jf-core` | FFI crates |
| `:shared` | generated bindings, Media3, Coil, AndroidX lifecycle | View or Compose UI code, `:app-*` |
| `:app-tv` | `:shared`, AndroidX Views, RecyclerView | Compose (not even as a dependency), `:app-phone` |
| `:app-phone` | `:shared`, Compose, Material 3 | `:app-tv` |
| `desktop/qml` | `Jf.*` modules, Rust QObjects from `jf-ffi-qt` | network calls, file access, `XMLHttpRequest` |
| `desktop/src` | Qt, OS graphics and compositing APIs | `jf-core` directly, any Jellyfin logic |

Two rules sit on top of the table:

- **Generated types stop at the core.** `jf-api-models` types never appear in `jf-core`'s public API; feature modules map them to `domain` records. A server API change then touches one mapping file, not three apps.
- **The facades add no logic.** `jf-ffi-kotlin` and `jf-ffi-qt` convert types and forward calls. A decision written in a facade would have to be written twice, so it belongs in `jf-core`.

## Inside the core

`jf-core` has four layers, and a layer calls only the layers below it. `Client` sits on top and is the only type the facades hold.

| Layer | Modules | Owns | Rules |
| --- | --- | --- | --- |
| 4. Entry point | `lib.rs` (`Client`) | The runtime, HTTP client, store and feature handles | Built once per app. Exposes one method per screen or action. |
| 3. Features | `session`, `library`, `playback`, `images`, `settings` | Use cases: cache-then-network loads, paging, the play decision, progress reports | Combine `api` and `store`. Return `domain` records. Hold no UI state. |
| 2. I/O | `api`, `store` | `api`: URLs, headers, JSON. `store`: SQL, migrations | The only place that knows endpoints (`api`) or SQL (`store`). No business rules. |
| 1. Domain | `domain` | Plain records and enums: `ItemId`, `ItemSummary`, `HomeRow`, `LibraryPage`, `StreamPlan`, `CoreError` | No I/O, no async. Owned data, cheap to clone. |

- **Runtime:** a Tokio runtime with at most two worker threads, as the architecture says, and one on the TV. SQLite runs on one dedicated thread fed by a channel, because `rusqlite` blocks.
- **Start-up:** `Client::new` returns at once. It opens the database and warms the HTTP client on the runtime, so the first screen never waits for set-up on the UI thread.
- **Cache-then-network:** a screen load reads SQLite, publishes that state, fetches from the server, writes the result in one transaction and publishes again. If the network fails, the cached state stays and an error is attached to it.
- **State inside the core:** each observable screen state lives in a `tokio::sync::watch` channel, so a slow UI only ever sees the latest value and nothing queues up.
- **Server versions:** version checks live in `api` alone. Feature code asks for capabilities ("supports Quick Connect") rather than comparing version numbers.

## How state reaches each UI

The core exposes three shapes of call, and every platform turns them into its own reactive state on its own UI thread.

| Shape | Example | Use for |
| --- | --- | --- |
| One-shot async call | `load_item_details(id)` | Data a screen loads once |
| Subscription | `observe_home()` returns a `HomeSubscription` with `async fn next()` | Screens that update: cached state first, then fresh data, then later changes |
| Command | `mark_watched(id)`, `report_progress(...)` | Actions; they return when the core has accepted them |

Subscriptions are pulled, not pushed: the UI awaits `next()` and the core never calls into Kotlin from its own threads. That avoids attaching Rust threads to the JVM and makes cancellation the same as for any other call.

|  | Android (TV and phone) | Desktop |
| --- | --- | --- |
| State holder | `ViewModel` in `:shared`, exposing `StateFlow<XxxUiState>` | Rust QObject in `jf-ffi-qt`, a `QAbstractListModel` for lists and `Q_PROPERTY`s for the rest |
| From core to holder | `flow { while (true) emit(sub.next() ?: break) }` in `viewModelScope` | Work spawned on the core runtime, result handed to the GUI thread with CXX-Qt's `qt_thread().queue()` |
| Mapping | Domain records mapped to immutable UI models on `Dispatchers.Default`, including formatted strings | Mapped in Rust before the queue call, so QML receives display-ready values |
| UI binds | TV: Fragment collects with `repeatOnLifecycle(STARTED)` and calls `ListAdapter.submitList`. Phone: `collectAsStateWithLifecycle()` | QML bindings to properties and model roles |
| UI thread does | Bind, lay out, draw, handle keys | Bind, lay out, draw, handle keys |
| UI thread never does | FFI calls that wait, JSON, SQL, image decoding | Rust calls that wait, JSON, SQL, image decoding |

Cancellation follows the screen's lifetime:

- **Android:** leaving a screen cancels `viewModelScope`. UniFFI drops the Rust future, which drops the HTTP request.
- **Desktop:** each QObject keeps an abort handle per running request. A new request of the same kind aborts the old one, and dropping the QObject aborts everything it started.
- **Core rule:** every async function must be safe to drop at any `.await`. Writes happen in one SQLite transaction at the end, so a cancelled load never leaves half a page in the cache.

## Errors across the FFI

The core returns one error enum, `CoreError`, that says what kind of failure happened; each UI turns the kind into its own words.

```rust
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("no connection to the server")]   Offline,
    #[error("request timed out")]             Timeout,
    #[error("signed out or token expired")]   Unauthorized,
    #[error("item not found")]                NotFound,
    #[error("server error {status}")]         Server { status: u16 },
    #[error("not supported: {what}")]         Unsupported { what: String },
    #[error("local storage failed")]          Storage,
    #[error("internal error {id}")]           Internal { id: String },
}
```

| Where | How errors look | Rules |
| --- | --- | --- |
| Inside `jf-core` | Each module may have its own `thiserror` enum; `From` impls fold them into `CoreError` at the feature boundary | No `anyhow` in the library. No strings as errors. |
| Kotlin | UniFFI generates a sealed `CoreException` with one subclass per variant | ViewModels catch `CoreException` and set an error UI state. Cancellation stays a `CancellationException` and is never caught as an error. |
| Desktop | Invokables never return `Result` to QML. Each QObject has `status` (Idle, Loading, Ready, Failed) and `errorKind` properties | No C++ exceptions cross into QML. |
| User text | Only the UIs: Android string resources, `qsTr()` in QML | The core never returns a sentence meant for the user. |

- **`Internal` carries an id.** The core logs the full cause with that id, and the UI can show it in small type, so a screenshot from a user leads straight to the log line.
- **Panics are bugs.** Release builds use `panic = "abort"`, so a panic ends the app and reaches the crash reporter. Code never uses panics or `catch_unwind` for control flow.
- **Retries live in the core.** Idempotent GETs retry twice with backoff on `Offline` and `Timeout`. Progress reports are queued in SQLite and sent later, and a playback-stop report is never dropped. The UIs don't retry on their own; they offer a retry button that calls the same method again.

## Player interface

The core decides what to play and each platform decides how: the core defines `PlayerBackend`, ExoPlayer and mpv implement it, and a core-owned `PlaybackSession` drives it.

```rust
/// Implemented in Kotlin (Media3) and in jf-ffi-qt (mpv).
#[uniffi::export(with_foreign)]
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

| The core (`PlaybackSession`) | The platform backend |
| --- | --- |
| Builds the device profile from the capabilities the platform reported | Probes capabilities once at start-up and hands them to the core |
| Calls PlaybackInfo, picks direct play, direct stream or transcode | Opens the URL in `StreamPlan` with hardware decoding |
| Chooses audio and subtitle tracks from user settings | Switches tracks inside the current stream when asked |
| Builds a new plan and calls `load` again when a track change needs a different stream | Renders video and subtitles, keeps the surface |
| Reports start, progress and stop to the server | Sends `PlayerEvent`s to `PlaybackSession::on_event` |

- **Backend calls return at once.** The core may call them from any thread. The Kotlin backend posts to ExoPlayer's application thread; the desktop backend queues onto the GUI thread.
- **Position events at most once a second.** The core needs position only for progress reports. Seek bars read position straight from the player at frame rate, never through the core.
- **Transport controls go straight to the player.** Pause, play and seek from the UI call the backend directly for instant response; the core learns from the events. Track and quality changes go through `PlaybackSession`.
- **Desktop wiring:** `jf-ffi-qt` implements `PlayerBackend` in Rust on libmpv's client API. mpv draws with its own GPU output into a native layer, and each OS composites the QML window on top (DirectComposition, Core Animation, Wayland subsurfaces, X11); the architecture doc has the details.
- **A second backend is just another implementation.** A libmpv player on Android plugs in without touching the core or any screen.

## Config and secrets

The repo holds no secrets at all: Jellyfin needs no API key of ours, and the only secret at run time is each user's access token, which lives in the platform's secure storage.

| What | Where it lives | Owner |
| --- | --- | --- |
| Server list, user id, device id | SQLite | Core |
| Access token | Behind the core's `SecretStore` trait: Android Keystore on Android, the OS keychain on desktop (through the Rust `keyring` crate: Windows Credential Manager, macOS Keychain, Secret Service on Linux) | Core asks, platform stores |
| User settings: audio and subtitle language, subtitle mode, max bitrate | SQLite `settings` table | Core, so every app behaves the same |
| Device-only settings, such as refresh-rate switching on the TV | DataStore on Android, `QSettings` on desktop | Platform |
| Build settings: log level, version, feature flags | Cargo features, Gradle `BuildConfig`, CMake `configure_file` | Build |
| Signing keys and store credentials | CI secrets only | CI |

- **The token is a `secrecy::SecretString`** inside the core, so it can't be printed by `Debug` or logged by accident.
- **Stream URLs can carry the token** as an `api_key` query parameter. The log layer strips that parameter, and stream URLs are logged at debug level only.
- **The device id is a random UUID** made on first run and kept in SQLite. Jellyfin uses it to tell sessions apart, so it must survive app updates.
- **Nothing of the user's leaves the device** except calls to their own Jellyfin server. No analytics SDKs; a crash reporter, if added later, needs its own decision record.

## Coding conventions

The rules for writing each component's code are in [Jellyfin client: coding conventions](conventions/shared.md), with one file each for the Rust core, the Android shared layer, the desktop bridge, the desktop glue, the Android TV UI, the Android phone UI and the desktop UI. The shared file, `docs/conventions/shared.md`, holds the rules they share: commits, branches, CI, and where we depart from common practice.
