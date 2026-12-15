# Jellyfin client: structure

*Dec 15, 2026*

## Goals

The client is three native apps over one shared Rust core, built so a weak Android TV feels instant and the server direct-plays instead of transcoding.

- **Platforms:** Android TV, Android phone and desktop, each with its own UI framework picked for that device.
- **Speed:** fast cold start, smooth 60 fps browsing with the D-pad, and playback that starts quickly.
- **Low CPU and RAM:** hardware decoding everywhere, no web views, and images requested at the size they are shown.
- **Direct play first:** each app tells the server exactly what it can decode, so the server sends the original file whenever it can.
- **One source of truth:** API, caching and playback rules are written once, in the core, so the three apps don't drift apart.

Suggested out of scope for the first version: iOS, a web client, offline downloads and live TV.

## Overall structure

One monorepo holds the Rust core and three apps; the two Android apps share a Kotlin module, and the desktop app reaches the core through CXX-Qt.

```mermaid
%% Three native apps share one Rust core; video goes straight to the server.
%% Solid arrows are calls; dashed arrows are video bytes from the server straight to the players.
flowchart TD
    TV["<b>Android TV app</b><br/>Android Views, RecyclerView<br/>D-pad focus, no Compose"]
    PHONE["<b>Android phone app</b><br/>Jetpack Compose<br/>Material 3 components"]
    DESK["<b>Desktop app</b><br/>Qt 6, QML interface<br/>Windows, macOS, Linux"]
    SHARED["<b>Android shared layer (Kotlin)</b><br/>Media3 ExoPlayer wrapper, MediaCodec hardware decoding<br/>UniFFI bindings, codec probe, image loading"]
    BRIDGE["<b>Desktop bridge and glue</b><br/>mpv window under the Qt UI<br/>Rust QObjects via CXX-Qt"]
    CORE["<b>Rust core (one crate, no UI)</b><br/>API client, models, SQLite cache, sign-in, settings<br/>Device profile, playback decisions, progress reporting, image URLs"]
    SERVER["<b>Jellyfin server</b><br/>Direct play when the device profile allows; transcode only as a fallback"]

    TV --> SHARED
    PHONE --> SHARED
    DESK --> BRIDGE
    SHARED -- UniFFI --> CORE
    BRIDGE -- CXX-Qt --> CORE
    CORE -- REST API --> SERVER
    SHARED -. media stream .-> SERVER
    BRIDGE -. media stream .-> SERVER
```

Solid arrows are calls; dashed lines are video bytes, which players fetch from the server directly, so the core never sits in the playback path.

| Part | Language | How it reaches the core |
| --- | --- | --- |
| Shared core | Rust | It is the core |
| Android TV and phone apps | Kotlin | UniFFI-generated Kotlin bindings |
| Desktop UI | QML | Rust QObjects exposed through CXX-Qt |
| Desktop video window and Qt glue | C++, kept thin | Hosts mpv's native window under the Qt UI; no direct core calls needed |

## Component docs

This page is the overview: the architecture, then the code structure, then the component skills. Each part of the client has its own folder in `docs/`, named after the component, with a `structure.md` for its in-depth design and a `conventions.md` for its coding rules. Rules that apply to every part are in the [common conventions](common/conventions.md).

| Component | Structure | Conventions | Covers |
| --- | --- | --- | --- |
| Rust core | [Rust core](rust-core/structure.md) | [Rust core file](rust-core/conventions.md) | Crates, layers, threads, cache, networking, playback decisions |
| Android shared layer | [Android shared layer](android-shared-layer/structure.md) | [Android shared layer file](android-shared-layer/conventions.md) | UniFFI bindings, the ExoPlayer wrapper, capability probing, image loading |
| Android TV UI | [Android TV UI](android-tv-ui/structure.md) | [Android TV UI file](android-tv-ui/conventions.md) | Views screens, D-pad focus, lists, low-end defaults |
| Android phone UI | [Android phone UI](android-phone-ui/structure.md) | [Android phone UI file](android-phone-ui/conventions.md) | Compose screens, state, picture-in-picture |
| Desktop bridge | [Desktop bridge](desktop-bridge/structure.md) | [Desktop bridge file](desktop-bridge/conventions.md) | Rust view models for QML, and driving mpv through libmpv's client API |
| Desktop glue | [Desktop glue and native video window](desktop-glue/structure.md) | [Desktop glue file](desktop-glue/conventions.md) | mpv's native window and handle, the UI layer on top, compositing on each OS, window sync, input |
| Desktop UI | [Desktop UI](desktop-ui/structure.md) | [Desktop UI file](desktop-ui/conventions.md) | QML modules, screens, the transparent player page |

## Shared core (Rust)

The core is one Rust crate with no UI: it owns everything that must behave the same on every platform, and each app only draws screens and plays video.

- **API client:** typed calls to the Jellyfin REST API using `reqwest` with rustls, on a small Tokio runtime of one or two worker threads. Models come from Jellyfin's OpenAPI spec, trimmed to the endpoints the apps use.
- **Sign-in:** server address, Quick Connect and password sign-in. The access token is handed to the platform's secure storage.
- **Cache:** SQLite through `rusqlite` for library pages, item details and resume points, so the home screen paints from disk before the network answers.
- **Playback decisions:** builds the device profile from the capabilities the platform reports, calls PlaybackInfo, picks direct play, direct stream or transcode, and returns a ready stream URL with audio and subtitle choices.
- **Progress reporting:** start, progress and stop reports to the server, watched state and settings.
- **Image URLs:** builds image URLs at the exact width, height and quality of each slot. The platform downloads and decodes the bytes.

The core never decodes video or images and never holds UI state. Media bytes go from the player straight to the server; the core only hands over the URL.

| Platform | How it calls the core | Notes |
| --- | --- | --- |
| Android TV and phone | Kotlin bindings generated by UniFFI; async Rust functions become suspend functions | UniFFI is Mozilla's binding generator, used in Firefox for Android |
| Desktop | CXX-Qt exposes Rust types as QObjects that QML calls directly | CXX-Qt 0.10 is pre-1.0, so pin the version |

### How the Android apps talk to the core

There is no Kotlin core: Kotlin is only the Android apps' UI and player layer, and it calls the one Rust core for everything else, so the TV, the phone and the desktop all run the same API, cache and playback code.

- **Why a bridge is needed:** Kotlin runs on Android's runtime, while the Rust core is compiled to native machine code in a `.so` library. The two can't call each other directly; they meet at a plain C interface, and writing that glue by hand (through JNI) is slow, repetitive and easy to get wrong.
- **What UniFFI is:** Mozilla's binding generator, the one Firefox for Android uses. We mark Rust functions and types with `#[uniffi::export]` and similar attributes, and UniFFI generates the Rust glue plus ready-to-use Kotlin code: classes, data classes, enums and exceptions that match the Rust ones.
- **What it looks like in Kotlin:** the generated code reads like a normal Kotlin library, and async Rust functions become `suspend` functions.

```rust
// Rust, in the core's Kotlin facade
#[uniffi::export]
impl Client {
    pub async fn load_home(&self) -> Result<HomeScreen, CoreError> { /* ... */ }
}
```

```kotlin
// Kotlin, generated by UniFFI and called from a ViewModel
val home: HomeScreen = client.loadHome()   // suspend fun, throws CoreException
```

- **What it costs:** every call copies its arguments and results across the boundary, which is why the core's API is coarse, one call per screen rather than one per item.
- **Desktop is different:** the Qt app doesn't use UniFFI. CXX-Qt plays the same role there, turning Rust types into QObjects that QML can use.

Keep the API coarse, with one call per screen ("load home", "load next library page") rather than many small calls, because every crossing into Kotlin copies data. Build the Android library for both arm64-v8a and armeabi-v7a, since many Android TV devices run a 32-bit system even on 64-bit chips.

## Android TV app

The TV app uses classic Android Views, because they draw with less work per frame than Compose on weak TV chips, which is where the earlier Compose attempt lagged.

- **Screens:** Activities and Fragments with plain RecyclerView rows and grids. Skip the Leanback toolkit: Google now lists it as deprecated, and its browse screens carry more than a home row needs. A small focus helper of our own replaces it.
- **D-pad focus:** standard View focus, with `nextFocus` attributes and a focus-search override on rows. The focus zoom is a property animation on a hardware layer, so it never triggers a relayout.
- **Lists:** fixed item sizes, one shared `RecycledViewPool` across home rows, `ListAdapter` so diffing runs off the main thread, and initial prefetch set on nested rows.
- **Images:** Coil or Glide into `ImageView`, requested at the poster slot's pixel size. Posters can use RGB\_565, which halves bitmap memory, with a capped memory cache.
- **Layouts:** flat `FrameLayout` or `ConstraintLayout` trees, no nested weights, and one window background so nothing paints twice.
- **Player screen:** Media3 ExoPlayer drawing into a `SurfaceView`, with a thin custom controls overlay that stays hidden until a key press.

Because the target TV is very low end, the TV app starts from the lightest defaults: RGB\_565 posters, a small image cache, no video or animated backdrops on browse screens, and the smallest poster size that still looks sharp from the couch.

The TV app and the phone app share one Android library module for the player wrapper, the core bindings and capability probing, so only the UI differs between them.

## Android phone app

The phone app uses Jetpack Compose, because phones have the headroom for it and touch layouts are much faster to build in it.

- **Screens:** Compose with Material 3, `LazyVerticalGrid` and `LazyRow` with stable keys and content types, and state held in ViewModels fed by the core.
- **Recomposition:** immutable UI models, `derivedStateOf` for scroll-driven values, and the Compose compiler reports checked so list items skip work when nothing changed.
- **Images:** Coil 3 `AsyncImage`, sized to the slot, the same image rules as the TV app.
- **Player:** the shared Media3 wrapper from the Android library module, with a Media3 session for the notification, lock screen and background audio.
- **Phone-only features:** picture-in-picture and casting can come later without touching the core.

If Compose on a mid-range phone ever shows the same jank as on the TV, the Views screens from the TV app are the fallback, since both apps already share everything below the UI.

## Desktop app

The desktop app is Qt 6 with a QML interface and libmpv for playback, one codebase for Windows, macOS and Linux. Qt won the [Desktop framework comparison](adr/0001-desktop-framework.md) because it is the only stack with shipping cross-platform mpv players built this way, such as KDE's Haruna and Jellyfin Desktop 2.0.

- **Languages:** QML for the UI, Rust for the core and the view models, and a thin C++ layer only for the native video window and Qt glue. CXX-Qt turns Rust types into QObjects that QML uses directly.
- **UI:** Qt Quick with QML compiled ahead of time by the Qt Quick compiler, `ListView` and `GridView` with delegate reuse, `Image` with `sourceSize` set so posters decode at display size, and `Loader` for screens that aren't visible yet.
- **Video:** mpv draws the video in its own native window with its best renderer, `gpu-next`, HDR included. The Qt Quick UI is a transparent layer on top that the operating system blends over it: DirectComposition on Windows, Core Animation layers on macOS, subsurfaces on Wayland and an overlay window on X11. Qt Quick keeps its default graphics backend on each OS. Details are in the [desktop glue doc](desktop-glue/structure.md).
- **Hardware decoding:** mpv picks the native path on each OS: D3D11VA on Windows, VideoToolbox on macOS, VA-API or NVDEC on Linux.
- **Licensing:** Qt under LGPLv3 means linking it dynamically and letting users swap in a modified Qt. Some Qt modules are GPL-only, so check each one before adding it.

Three points shape the desktop design:

- **Video window work on each OS:** the layered window needs its own code for each windowing system, keeps the video and UI layers in step on resize, scale changes and fullscreen, and sends all input through the Qt layer with mpv's own input turned off. Wayland is the riskiest part, because mpv can't be embedded there by window id, so it gets the first spike.
- **Player behind an interface:** the desktop player implements the core's player interface (load, play, seek, tracks, events), so the window work stays in the desktop glue and no screen depends on it.
- **CXX-Qt is pre-1.0:** it is at version 0.10 from KDAB and used in KDE's own Rust guide, so expect some API changes on upgrades. The Qt Company's Qt Bridge for Rust is still a technology preview.

| Rank | Option | Strength | Weakness |
| --- | --- | --- | --- |
| 1 (chosen) | Qt 6 + QML + libmpv | mpv's best renderer with HDR, native code with no web engine, GPU-drawn UI | Pre-1.0 Rust bindings, C++ build tooling, video window code for each OS |
| 2 | Flutter + media\_kit | Fladder already ships a Jellyfin client on it; flutter\_rust\_bridge is mature | Dart runtime, a desktop renderer that only recently became the default, a player library resting on about two maintainers |
| 3 | Slint | Pure Rust and small | The mpv-to-texture bridge would be ours to build; only a proof of concept exists |

Published memory figures for these frameworks are idle or hello-world numbers from single tests, and none covers video playback, so treat them as rough and measure this app against the budgets below on all three systems. Electron and Tauri are out: web engines cost the most RAM, and Tauri's mpv plugin works only on Windows.

## Playback

The biggest performance win is on the server side: an accurate device profile lets Jellyfin send the original file, so nothing is transcoded and the device decodes in hardware.

1. The platform probes what it can play: on Android, the hardware decoders from `MediaCodecList`, HDR support of the display and audio passthrough formats; on desktop, mpv decodes nearly everything, so the profile is broad.
2. The core turns that into a Jellyfin device profile and posts it with the PlaybackInfo request for the item.
3. The server answers with media sources marked direct play, direct stream (remux only) or transcode.
4. The core picks the cheapest option, adds the chosen audio and subtitle tracks, and hands the stream URL to the player.
5. The player reports position back through the core every few seconds.

| Platform | Player | Decoding | Notes |
| --- | --- | --- | --- |
| Android TV | Media3 ExoPlayer | MediaCodec hardware decoders, tunneled playback where the TV supports it | Audio passthrough to the receiver; Media3's FFmpeg extension decodes audio the TV lacks, which is far cheaper than a server transcode |
| Android phone | Media3 ExoPlayer (shared wrapper) | MediaCodec hardware decoders | Media3 session for background audio and lock screen controls |
| Desktop | libmpv | D3D11VA, VideoToolbox, VA-API or NVDEC | Draws in its own native window under the Qt UI; handles every subtitle format itself |

Subtitles are the usual hidden cause of transcoding. Text formats such as SRT and WebVTT are sent separately and drawn by the player. Fully styled ASS subtitles need a libass add-on on Android; without one the server burns them into the video, which forces a full transcode. An optional second Android player built on libmpv (as in mpv-android) can cover files ExoPlayer can't play.

## Performance strategy and budgets

Every budget below is a proposed starting target, measured on a release build on the weakest device, and tightened once the actual TV model is known.

| Metric | Proposed target | Where | How to measure |
| --- | --- | --- | --- |
| Cold start to home rows painted | under 1.5 s | TV | Macrobenchmark `StartupTimingMetric` |
| Frame time while scrolling a row | 95% of frames under 16.7 ms | TV, phone | Macrobenchmark `FrameTimingMetric`, `dumpsys gfxinfo` |
| Press of play to first video frame | under 2 s on the home network, direct play | All | Time from the press to Media3's first rendered frame, or mpv's playback-restart event |
| Dropped frames during playback | none in a 10 minute 4K sample | All | Media3 decoder counters, mpv stats overlay |
| App memory while browsing | under 150 MB | TV | `dumpsys meminfo` (PSS) |
| App memory on the home screen | under 150 MB | Desktop | Task Manager, Activity Monitor, heaptrack on Linux |
| App CPU during direct play | near idle, decoding in hardware | All | Perfetto on Android, the OS profiler on desktop |

- **Builds:** R8 full mode, a baseline profile and a startup profile generated by Macrobenchmark, and the Rust core built with LTO, `panic = "abort"` and stripped symbols.
- **Startup:** paint home from the SQLite cache first, set up the core on a background thread, and defer anything the first screen doesn't need.
- **Data:** page libraries with start index and limit, and ask only for the fields each screen shows.
- **Images:** sized URLs for each slot, WebP where the server offers it, capped memory caches, and prefetch of the next row only.
- **Tracing:** Perfetto on Android, the QML profiler on desktop, and `tracing` spans in the core so a slow screen can be traced from the tap to the network call.

Run the benchmarks on the real TV before each release and keep the numbers in the repo, so a slowdown shows up as a change in a table rather than a feeling.

## Tradeoffs and open questions

A Rust core fits because the desktop app is native C++ and Qt, not the JVM; Kotlin Multiplatform would only win if desktop ran on the JVM.

| Choice | What it buys | What it costs |
| --- | --- | --- |
| Rust core over Kotlin Multiplatform | One native library usable from Kotlin and C++, no garbage collector, small and predictable memory | An FFI layer to maintain, cargo-ndk in the Android build, and no official Jellyfin Rust SDK (Jellyfin does publish one for Kotlin) |
| Separate UI per platform | The lightest UI on each device, Views on the TV | Three UIs to build and keep in step |
| Views on TV, Compose on phone | Speed where the hardware is weak, fast building where it isn't | Two Android UI styles in one repo |
| Qt and QML on desktop | Native speed and mpv's best renderer, HDR included, on all three OSes | C++ and QML beside Rust and Kotlin, plus video window code for each windowing system |

Still open:

- **Which TV:** the model, chip and RAM of the target TV will set the final TV budgets. It is very low end, so every TV choice assumes the weakest hardware until then.
- **Styled subtitles on Android:** add a libass add-on, or accept that ASS subtitles are burned in and transcoded.
- **Second Android player:** whether to add libmpv as a fallback for files ExoPlayer can't play.
- **Oldest server version:** which Jellyfin server versions the core must support.
- **Later features:** offline downloads, casting and live TV, none of which change the core's shape.

## Suggested build order

Start with the Rust core and the desktop app, because both can be built and tested remotely. The Android TV app stays the main performance target and follows once the laptop and the TV are reachable.

1. **Core skeleton:** sign-in, home rows, library paging and image URLs, with a small command-line tool to exercise them.
2. **Playback in the core:** capability input, device profile, PlaybackInfo, progress reporting and the player interface each app implements.
3. **Desktop app:** QML screens, the CXX-Qt bridge and mpv's native video window with the UI layered on top, starting with a small spike of that window on each OS, Wayland first, with a poster grid and 4K HEVC playback measured wherever it can run remotely.
4. **Android bindings:** UniFFI Kotlin bindings and the shared Android module, built and unit-tested remotely, plus a benchmark of one call across the boundary.
5. **TV app:** home screen, library grid, item details and the ExoPlayer screen, tested on the real TV once the laptop is reachable and measured against the TV budgets.
6. **Phone app:** Compose screens on the same Android module, with background audio.
7. **Hardening:** subtitles, audio passthrough, caching rules and the benchmark run before each release.

Even while desktop comes first, the core is designed for the weak TV: coarse calls, small memory use and nothing that only a desktop could afford.

The repo is one monorepo: `core/` as a Cargo workspace, `android/` as one Gradle build with the shared module, `app-tv` and `app-phone`, and `desktop/` as a CMake project that links the core.

The repo also carries its own design notes and agent skills:

- **`docs/`:** a folder per component with its `structure.md` and `conventions.md`, written before that component's code and revised after it, so the design and the code stay in step.
- **`.claude/skills/`:** one skill per component, holding that component's rules for coding agents.

The shared coding conventions are in [docs/common/conventions.md](common/conventions.md), and each component's rules are in its own `conventions.md`.

## Code structure

### Purpose and ground rules

This section turns the architecture above into a repo layout and working rules: where code goes and which way dependencies point. The coding rules are in each component's `conventions.md`, linked at the end. Where this section and the architecture above disagree, the architecture wins and this section gets fixed.

- **Rust does everything it reasonably can:** API, cache, playback decisions, progress, image URLs, settings, and desktop screen logic. Kotlin and C++ draw screens, play video and reach OS services.
- **C++ stays thin:** the app entry point, and the desktop glue that sets up the native video window. If a C++ or QML file makes a decision about Jellyfin data, that decision belongs in Rust.
- **Speed rules are code rules:** the budgets above are checked by benchmarks, and the performance rules in the conventions are review blockers, not suggestions.
- **Community standards by default:** each language uses its mainstream formatter, linter and naming guide. Every departure is listed in the common conventions with its reason.

`jf` is a placeholder for the app's name in crate, package and module names. Rename it once, everywhere, when the app has a name.

### Repository layout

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
├─ .claude/skills/                one skill per component, same names as the docs/ folders
│  ├─ rust-core/SKILL.md
│  ├─ android-shared-layer/SKILL.md
│  ├─ desktop-bridge/SKILL.md
│  ├─ desktop-glue/SKILL.md
│  ├─ android-tv-ui/SKILL.md
│  ├─ android-phone-ui/SKILL.md
│  └─ desktop-ui/SKILL.md
├─ docs/                          docs live next to the code they describe
│  ├─ structure.md                high-level structure: architecture, repo layout, skills
│  ├─ common/                     rules every component follows
│  │  └─ conventions.md
│  ├─ rust-core/                  one folder per component, written before its code
│  │  ├─ structure.md             the component's design
│  │  └─ conventions.md           the component's coding rules
│  ├─ android-shared-layer/       same two files
│  ├─ desktop-bridge/
│  ├─ desktop-glue/
│  ├─ android-tv-ui/
│  ├─ android-phone-ui/
│  ├─ desktop-ui/
│  ├─ adr/                        decision records
│  └─ benchmarks/                 benchmark results per release
├─ tools/                         build the .so, regenerate models, bump versions
└─ .github/workflows/             CI
```

Each component has a folder in `docs/`, named after the component. Its `structure.md` holds that component's structure: its modules and files, its public types, what it calls across boundaries, its threads and its test plan. The doc is written and reviewed before the component's code, the code follows it, and the doc is revised in the same pull request whenever the code changes its structure, so it always matches the code.

Each component also has an agent skill in `.claude/skills/<component>/SKILL.md`. A skill is short: it tells an agent working on that component's code to read `docs/<component>/structure.md` for structure and `docs/<component>/conventions.md` for rules, and it repeats the workflow every component follows. It points to those docs rather than copying them, so there is only one place to keep current.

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

### Module boundaries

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

### Inside the core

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

### How state reaches each UI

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

### Errors across the FFI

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

### Player interface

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
- **Desktop wiring:** `jf-ffi-qt` implements `PlayerBackend` in Rust on libmpv's client API. mpv draws with its own GPU output into a native layer, and each OS composites the QML window on top (DirectComposition, Core Animation, Wayland subsurfaces, X11); the [desktop glue structure](desktop-glue/structure.md) has the details.
- **A second backend is just another implementation.** A libmpv player on Android plugs in without touching the core or any screen.

### Config and secrets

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

### Coding conventions

The rules for writing each component's code are in its own `conventions.md`: the Rust core, the Android shared layer, the desktop bridge, the desktop glue, the Android TV UI, the Android phone UI and the desktop UI each have one. The common file, [docs/common/conventions.md](common/conventions.md), holds the rules they share: commits, branches, CI, and where we depart from common practice.

## Component skills

These are the seven agent skills, one per component, in `.claude/skills/<component>/SKILL.md`. An agent working on a component loads that component's skill, which sends it to the right docs and the workflow to follow.

### How the skills are built

- **They point, they don't copy.** Each skill tells the agent to read the component's `docs/<component>/structure.md` and `docs/<component>/conventions.md`, so there is one place to keep current. The only rules a skill repeats are the workflow and the checks to run.
- **Names match everywhere.** The skill folder and the component's folder in `docs/` share one name: `rust-core`, `android-shared-layer`, `desktop-bridge`, `desktop-glue`, `android-tv-ui`, `android-phone-ui`, `desktop-ui`.
- **The description decides when a skill loads.** It names the folders and the kinds of work that should trigger it, because agents pick skills from the description alone.
- **Every skill carries the same workflow:** document the structure in `docs/<component>/structure.md` first and get it reviewed, then split the work into small subtasks, then write the code, then revise the doc so it matches the code (rules SH-5 and SH-8 in the shared conventions).

### Where the skills point

The skills live in `.claude/skills/<component>/SKILL.md` and point to this page, the component's own `structure.md` and `conventions.md`, and the [common conventions](common/conventions.md). The root `CLAUDE.md` points agents to both. The gradle and CMake commands in the skills assume the setup the conventions describe; if the build root's `README.md` names different tasks, the README wins.
