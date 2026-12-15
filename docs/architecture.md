# Jellyfin client architecture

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

This page is the overview. Each part of the client has its own in-depth architecture doc and its own file in the [coding conventions](conventions/shared.md). Rules that apply to every part are in the [Shared conventions file](conventions/shared.md).

| Component | Architecture | Conventions | Covers |
| --- | --- | --- | --- |
| Rust core | [Rust core](components/rust-core.md) | [Rust core file](conventions/rust-core.md) | Crates, layers, threads, cache, networking, playback decisions |
| Android shared layer | [Android shared layer](components/android-shared-layer.md) | [Android shared layer file](conventions/android-shared-layer.md) | UniFFI bindings, the ExoPlayer wrapper, capability probing, image loading |
| Android TV UI | [Android TV UI](components/android-tv-ui.md) | [Android TV UI file](conventions/android-tv-ui.md) | Views screens, D-pad focus, lists, low-end defaults |
| Android phone UI | [Android phone UI](components/android-phone-ui.md) | [Android phone UI file](conventions/android-phone-ui.md) | Compose screens, state, picture-in-picture |
| Desktop bridge | [Desktop bridge](components/desktop-bridge.md) | [Desktop bridge file](conventions/desktop-bridge.md) | Rust view models for QML, and driving mpv through libmpv's client API |
| Desktop glue | [Desktop glue and native video window](components/desktop-glue.md) | [Desktop glue file](conventions/desktop-glue.md) | mpv's native window and handle, the UI layer on top, compositing on each OS, window sync, input |
| Desktop UI | [Desktop UI](components/desktop-ui.md) | [Desktop UI file](conventions/desktop-ui.md) | QML modules, screens, the transparent player page |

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
- **Video:** mpv draws the video in its own native window with its best renderer, `gpu-next`, HDR included. The Qt Quick UI is a transparent layer on top that the operating system blends over it: DirectComposition on Windows, Core Animation layers on macOS, subsurfaces on Wayland and an overlay window on X11. Qt Quick keeps its default graphics backend on each OS. Details are in the [desktop glue doc](components/desktop-glue.md).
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

- **`docs/`:** one doc per component, written before that component's code and revised after it, so the design and the code stay in step.
- **`.claude/skills/`:** one skill per component, holding that component's rules for coding agents.

The shared coding conventions and one file of rules per component are in [Jellyfin client: coding conventions](conventions/shared.md).
