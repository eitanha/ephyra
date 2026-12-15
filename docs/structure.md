# Jellyfin client: structure

**Read when:** before any change, and whenever a change crosses a component boundary.
**Covers:** the components, each one's role, how they depend on each other, the contracts between them (calls, errors, playback), app-wide budgets, decisions that hold across components, and the top-level repo layout.
**Not here:** anything inside one component (its `docs/<component>/structure.md`), coding rules ([common conventions](common/conventions.md) and `docs/<component>/conventions.md`), sequencing and open questions ([plan.md](plan.md)).

## Priorities

Design choices serve these, in this order:

1. **Low-end Android TV first.** The TV is the main performance target. A choice that is fine on desktop but costly on the TV is wrong.
2. **Speed, low CPU, low RAM.** Hardware decoding everywhere, no web views, images requested at the size they are drawn.
3. **Direct play.** Each app reports exactly what it can decode, so the server sends the original file whenever it can.
4. **One implementation.** API, caching and playback rules are written once, in the Rust core.

## Components

Three native apps over one Rust core. The two Android apps share one Kotlin library; the desktop app reaches the core through CXX-Qt.

```mermaid
%% Solid arrows are calls; dashed arrows are video bytes from the server straight to the players.
flowchart TD
    TV["<b>Android TV UI</b>"]
    PHONE["<b>Android phone UI</b>"]
    DUI["<b>Desktop UI</b>"]
    SHARED["<b>Android shared layer</b>"]
    BRIDGE["<b>Desktop bridge</b>"]
    GLUE["<b>Desktop glue</b>"]
    CORE["<b>Rust core</b>"]
    SERVER["<b>Jellyfin server</b>"]

    TV --> SHARED
    PHONE --> SHARED
    DUI --> BRIDGE
    GLUE --> BRIDGE
    SHARED -- UniFFI --> CORE
    BRIDGE -- CXX-Qt --> CORE
    CORE -- REST API --> SERVER
    SHARED -. media stream .-> SERVER
    BRIDGE -. media stream .-> SERVER
```

| Component | Root folder | Language | Role | Docs |
| --- | --- | --- | --- | --- |
| Rust core | `core/crates/jf-core` and its support crates | Rust | Every Jellyfin rule: API, cache, sign-in, settings, playback decisions, progress reports, image URLs | [structure](rust-core/structure.md), [conventions](rust-core/conventions.md) |
| Android shared layer | `core/crates/jf-ffi-kotlin`, `android/shared` | Rust (UniFFI), Kotlin | Connects the core to Android: bindings, screen logic, the ExoPlayer backend, capability probe, token store | [structure](android-shared-layer/structure.md), [conventions](android-shared-layer/conventions.md) |
| Android TV UI | `android/app-tv` | Kotlin, Android Views | TV screens and D-pad focus | [structure](android-tv-ui/structure.md), [conventions](android-tv-ui/conventions.md) |
| Android phone UI | `android/app-phone` | Kotlin, Jetpack Compose | Phone screens | [structure](android-phone-ui/structure.md), [conventions](android-phone-ui/conventions.md) |
| Desktop bridge | `core/crates/jf-ffi-qt` | Rust, CXX-Qt | Connects the core to Qt: screen logic for QML, the mpv backend | [structure](desktop-bridge/structure.md), [conventions](desktop-bridge/conventions.md) |
| Desktop glue | `desktop/src` | C++20, Objective-C++ | Entry point; the native window that stacks mpv's video layer under the QML UI layer | [structure](desktop-glue/structure.md), [conventions](desktop-glue/conventions.md) |
| Desktop UI | `desktop/qml` | QML | Desktop screens; the transparent player page | [structure](desktop-ui/structure.md), [conventions](desktop-ui/conventions.md) |

Players fetch media from the server directly; the core hands over a URL and is never in the playback data path.

## Terms

- **Core:** the Rust core.
- **FFI crate:** `jf-ffi-kotlin` (UniFFI) or `jf-ffi-qt` (CXX-Qt). Converts types and forwards calls between the core and one platform.
- **Screen logic:** per-screen state and actions a UI binds to: a ViewModel in the Android shared layer, a screen QObject in the Desktop bridge.
- **`PlayerBackend`:** the core's player trait, implemented by the Android shared layer (ExoPlayer) and the Desktop bridge (libmpv).
- **Video layer, UI layer:** on desktop, mpv draws into its own native surface (video layer); the QML window is a transparent layer the OS composites on top (UI layer).
- **`jf`:** placeholder for the app's name in crate, package and module names.

## Dependencies

Every dependency points toward the core. Each box is its own crate or Gradle module, so a wrong-way import fails to compile.

```mermaid
%% An arrow means "depends on".
flowchart TD
    APPTV["<b>app-tv</b>"] --> SHARED["<b>android/shared</b>"]
    APPPHONE["<b>app-phone</b>"] --> SHARED
    SHARED --> FFIKT["<b>jf-ffi-kotlin</b>"]
    QML["<b>desktop/qml</b>"] --> FFIQT["<b>jf-ffi-qt</b>"]
    QML --> SRC["<b>desktop/src</b>"]
    SRC --> FFIQT
    FFIKT --> CORE["<b>jf-core</b>"]
    FFIQT --> CORE
```

- `jf-core` depends on no FFI crate, UI toolkit or platform code.
- The two FFI crates do not depend on each other.
- `app-tv` and `app-phone` do not depend on each other; `app-tv` does not depend on Compose.
- `desktop/src` and `desktop/qml` do not call `jf-core` directly.
- mpv is a leaf: the Desktop glue creates its handle, the Desktop bridge drives it.
- FFI crates convert and forward only; any decision belongs in `jf-core`.

## Calls between the core and the UIs

The core exposes three call shapes. Each FFI side turns them into state on its UI thread; how is in the [Android shared layer](android-shared-layer/structure.md) and [Desktop bridge](desktop-bridge/structure.md) docs.

| Shape | Example | Use for |
| --- | --- | --- |
| One-shot async call | `load_item_details(id)` | Data a screen loads once |
| Subscription | `observe_home()` returns a `HomeSubscription` with `async fn next()` | Screens that update: cached state, then fresh data, then later changes |
| Command | `mark_watched(id)`, `report_progress(...)` | Actions; returns once the core has accepted it |

- **Pulled, not pushed.** UIs await `next()`. The core never calls into Kotlin or C++ from its own threads, except the `PlayerBackend` and `SecretStore` traits, whose methods return at once.
- **Coarse.** One crossing per screen load or page, never per list item.
- **Cancelable.** Every async core function is safe to drop at any `.await`. Each UI drops its calls when the screen closes.

## Errors

The core returns one error enum that names the kind of failure. UIs turn the kind into user text; the core never returns sentences.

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

- `Internal` carries an id under which the core logged the cause.
- Release builds use `panic = "abort"`.
- Retries live in the core; UIs offer a retry button that calls the same method again.

## Playback

The core decides what to play; the platform player opens a URL and reports events.

1. The platform probes its decoding capabilities once at start-up and hands them to the core.
2. The core builds a Jellyfin device profile and posts it with the PlaybackInfo request.
3. The server marks each media source direct play, direct stream (remux) or transcode.
4. The core picks the cheapest, chooses audio and subtitle tracks, and hands a `StreamPlan` to the `PlayerBackend`.
5. The backend sends `PlayerEvent`s; the core reports progress to the server.

| Platform | Backend | Decoding |
| --- | --- | --- |
| Android TV and phone | Media3 ExoPlayer, in the Android shared layer | MediaCodec hardware |
| Desktop | libmpv with `vo=gpu-next`, in the Desktop bridge; window from the Desktop glue | D3D11VA, VideoToolbox, VA-API or NVDEC |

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

| Core (`PlaybackSession`) | Backend |
| --- | --- |
| Builds the device profile from reported capabilities | Probes capabilities |
| Picks direct play, direct stream or transcode | Opens the `StreamPlan` URL with hardware decoding |
| Chooses tracks from user settings; builds a new plan when a track change needs a new stream | Switches tracks inside the current stream when asked |
| Reports start, progress and stop to the server | Renders video and subtitles; sends events |

- Backend methods return at once and may be called from any thread.
- `Position` events at most once a second; seek bars read position from the player.
- Pause, play and seek go straight from the UI to the player; track and quality changes go through `PlaybackSession`.

## Config and secrets

The repo holds no secrets. The only run-time secret is each user's access token.

| What | Lives in | Owner |
| --- | --- | --- |
| Server list, user id, device id, user settings | SQLite | Rust core |
| Access token | Behind the core's `SecretStore` trait: Android Keystore, OS keychain on desktop | Core asks, platform stores |
| Device-only settings (such as TV refresh-rate switching) | DataStore on Android, `QSettings` on desktop | Platform |
| Signing keys, store credentials | CI secrets | CI |

No data leaves the device except calls to the user's own server.

## Performance budgets

Release builds on the weakest device. Provisional until the TV model is known ([plan.md](plan.md)). Component budgets are in each component's `structure.md`.

| Metric | Target | Where |
| --- | --- | --- |
| Cold start to home rows painted | < 1.5 s | TV |
| Frame time while scrolling a row | 95% of frames < 16.7 ms | TV, phone |
| Press of play to first frame | < 2 s, home network, direct play | All |
| Dropped frames during playback | 0 in a 10 min 4K sample | All |
| App memory while browsing | < 150 MB | TV, desktop |
| App CPU during direct play | near idle (hardware decode) | All |

## Key decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Rust core, not Kotlin Multiplatform | One native library for Kotlin and C++; no GC; predictable memory | Two FFI layers; cargo-ndk in the Android build; no official Jellyfin Rust SDK |
| A separate UI per platform | The lightest UI on each device | Three UIs to keep in step |
| Views on TV, Compose on phone | Less work per frame on the weak TV; fast building on phone | Two Android UI styles |
| Qt 6 + QML + libmpv on desktop, mpv in its own native window under a composited QML layer ([ADR 0001](adr/0001-desktop-framework.md)) | Native speed, no web engine, mpv's best renderer and HDR | One compositing backend per windowing system; CXX-Qt is pre-1.0 |
| Qt linked dynamically under LGPLv3 | No commercial Qt license | GPL-only Qt modules excluded |

## Repository layout

Three build roots, each building on its own. Folders below a component's root are in that component's `structure.md`.

```text
jf/
├─ core/                    Cargo workspace
│  └─ crates/
│     ├─ jf-core/           Rust core (with jf-api-models, jf-cli, jf-test-support)
│     ├─ jf-ffi-kotlin/     Android shared layer
│     └─ jf-ffi-qt/         Desktop bridge
├─ android/                 Gradle build
│  ├─ shared/               Android shared layer
│  ├─ app-tv/               Android TV UI
│  └─ app-phone/            Android phone UI
├─ desktop/                 CMake build
│  ├─ src/                  Desktop glue
│  └─ qml/                  Desktop UI
├─ docs/                    this file, plan.md, common/, one folder per component, adr/, benchmarks/
├─ tools/                   build and codegen scripts
├─ .github/workflows/       CI
└─ CLAUDE.md                entry point for coding agents
```
