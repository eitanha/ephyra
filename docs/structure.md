# Ephyra: structure

**Read when:** before any change, and whenever a change crosses a component boundary.
**Covers:** the components and how they depend on each other, how they work together, project-wide rules, budgets and decisions, and the repo layout.
**In depth:** each component has its own `docs/<component>/structure.md`, linked in the table below.
**Building the first version:** [Android TV prototype plan](prototype-plan.md), across the core, the Android shared layer and the TV app.
**What to do next:** [the issues on Linear](https://linear.app/eitanha/project/ephyra-77e916bbc94a).
**Running an app without a Jellyfin server:** [mock server](mock-server.md).

Ephyra is the codename of this Jellyfin client. Every Rust crate name starts with `ephyra-`.

## Priorities

Design choices serve these, in this order: client performance, then server performance, then code design.

1. **Fast on a low-end Android TV.** Start-up, scrolling, CPU and RAM are judged there first. A choice that is fine on desktop but costly on the TV is wrong.
2. **Direct play.** Transcoding is the most expensive thing a client can ask of the server. Each app reports exactly what it can decode, so the server sends the original file whenever it can.
3. **Simple code.** Small components with small interfaces, as the [code guide](code-guide.md) describes. Code gets more complicated for speed only when a measurement on the TV misses a [budget](#performance-budgets).
4. **One implementation.** API, caching and playback rules are written once, in the Rust core.

## Components

Three native apps over one Rust core. Each platform's folder holds everything that platform needs, including the Rust crate that connects it to the core. Desktop targets macOS and Linux on Wayland first; Windows and Linux on X11 come later.

```mermaid
%% Solid arrows are calls; dashed arrows are video bytes from the server straight to the players.
flowchart TD
    TV["<b>Android TV UI</b>"]
    MOBILE["<b>Android mobile UI</b>"]
    SHARED["<b>Android shared layer</b>"]
    DUI["<b>Desktop UI</b>"]
    PLAYER["<b>Desktop player</b>"]
    CORE["<b>Rust core</b>"]
    SERVER["<b>Jellyfin server</b>"]

    TV --> SHARED
    MOBILE --> SHARED
    SHARED -- UniFFI --> CORE
    DUI --> CORE
    DUI --> PLAYER
    PLAYER -- PlayerBackend --> CORE
    CORE -- REST API, WebSocket --> SERVER
    SHARED -. media stream .-> SERVER
    PLAYER -. media stream .-> SERVER
```

| Component | Folder | Language | Role |
| --- | --- | --- | --- |
| [Rust core](core/structure.md) | `core/` | Rust | Every Jellyfin rule: API, sign-in, caching, playback decisions, progress reports, persistent state, logging |
| [Android shared layer](android-shared/structure.md) | `android/shared/` | Kotlin, Rust (UniFFI) | Connects the core to both Android apps: binding crate, core library, view models, ExoPlayer, image loading, token store |
| [Android TV UI](android-tv/structure.md) | `android/app-tv/` | Kotlin, Jetpack Compose | TV screens and D-pad focus |
| [Android mobile UI](android-mobile/structure.md) | `android/app-mobile/` | Kotlin, Jetpack Compose | Phone and tablet screens |
| [Desktop UI](desktop-ui/structure.md) | `desktop/ui/` | QML, Rust (CXX-Qt), a little C++ | Desktop screens, view models, app window, image loading |
| [Desktop player](desktop-player/structure.md) | `desktop/player/` | Rust, plus OS-specific native code | libmpv and the video output |

## Dependencies

Every dependency points toward the core. Each box is its own crate or Gradle module, so a wrong-way import fails to compile.

```mermaid
%% An arrow means "depends on".
flowchart TD
    APPTV["<b>app-tv</b>"] --> SHARED["<b>android/shared</b> (Kotlin)"]
    APPMOBILE["<b>app-mobile</b>"] --> SHARED
    SHARED --> FFIKT["<b>ephyra-ffi-kotlin</b>"]
    QML["<b>desktop/ui</b> (QML, main)"] --> FFIQT["<b>ephyra-desktop</b>"]
    FFIQT --> PLAYER["<b>ephyra-player</b>"]
    FFIKT --> CORE["<b>ephyra-core</b>"]
    FFIQT --> CORE
    PLAYER --> CORE
```

- `ephyra-core` depends on no UI toolkit, player or platform code. Its only binding-related dependency is UniFFI, behind an optional feature.
- `ephyra-ffi-kotlin` and `ephyra-desktop` do not depend on each other, and neither do the two Android apps.
- `ephyra-ffi-kotlin` is a **binding crate**: it packages, converts and forwards only. The desktop needs none, because its view models are Rust and call the core directly.

## Wiring

Each platform has one wiring module, the only code that names concrete types. It creates the player, the token store and the `Client`, and hands them out as interfaces ([code guide](code-guide.md#dependencies)).

| Platform | Wiring module lives in |
| --- | --- |
| Android | `AppContainer` in the Android shared layer, so both apps use the same wiring |
| Desktop | `ephyra-desktop`, so its view models never name `ephyra-player` |

## Screen logic

Each platform has its own **view models**: Kotlin ViewModels in the Android shared layer, Rust `QObject`s in `ephyra-desktop`. They are written twice, so they stay thin:

- A view model loads what its page shows and holds that state: loading, error, selection. Android has one per page; the desktop has [one per kind of data](desktop-ui/structure.md#loading-data), which its QML pages combine.
- Anything that must come out the same on every platform belongs in `ephyra-core`.
- The core knows nothing about pages, so adding a page does not change it.

## How the parts work together

- **Screens:** a page's view model asks the core for the data the page needs, using a few general calls, and holds the result as the page's state. It shows the stored data first, then the server's answer, then later changes. [Calls](core/calls.md), [caching](core/caching.md)
- **User actions:** the core sends watched and favorite marks to the server, and every open page shows them once it accepts. [User changes](core/server-data.md#user-changes)
- **Playback:** the core decides what to play and hands a URL to the platform's player through the `PlayerBackend` trait. The player fetches the media from the server directly, so video never passes through the core. [Playback](core/playback.md)
- **Images:** the core builds the URLs; the platforms download, cache and draw them. [Image URLs](core/images.md)
- **Servers and sign-in:** the core finds servers, picks the address and signs in; the UIs draw the screens. [Servers and sign-in](core/servers.md)
- **Errors:** the core returns the kind of failure; the UIs turn it into text. [Errors](core/errors.md)
- **Logs:** every component's logs, crashes included, go through the core's, and the user can send them to their own server. [Logging](core/logging.md)

## Project-wide rules

- Video is decoded in hardware on every platform, and no app uses a web view.
- UI threads never wait on the core, and the core never waits on a UI thread: calls in either direction only queue work.
- No data leaves the device except calls to the user's own server.
- Ephyra is under the [GPL-3.0](../LICENSE). A library is only added when its license fits: MIT, BSD, ISC, Apache-2.0, MPL-2.0 and LGPL do.
- The repo holds no secrets. Signing keys are on the computer that builds releases, with their passwords in its Keychain, and they are CI secrets too. Each user's access token is in the device's secure storage.

## Stable and nightly

Both Android apps come in two versions, which can be installed next to each other. Each has its own sign-ins and settings.

| | Stable | Nightly |
| --- | --- | --- |
| **App id** | `ephyra.tv`, `ephyra.mobile` | The same with `.nightly` |
| **In the launcher** | Ephyra, on black | Ephyra Nightly, on [another color](../android/shared/src/nightly/res/values/nightly.xml) |
| **Version** | Raised by hand for each release | The stable one and the commit, such as `0.1.0-beta.1-nightly.f9a79ba` |
| **Built with** | `android/release/release.sh stable`, or by CI from a version tag | `android/release/release.sh nightly`, or by CI once a day when `main` has changed |
| **On GitHub** | A release for each version | One pre-release, `nightly`, which is replaced each time |
| **Key** | The release key | One of its own, from `create-nightly-key.sh` |

- **They are installed by hand.** Neither looks for updates.
- **An update only installs with the same key,** so both keys need a backup.

## Performance budgets

Measured on the TV (quad Cortex-A55, 2 GB RAM) before each release, with a release build. The reference is the official Jellyfin app for Android TV, on the same TV, server and library. Mobile and desktop are measured only when something feels slow.

| Metric | Target |
| --- | --- |
| Cold start to home rows painted | No worse than the reference |
| Back to a page just visited | No worse than the reference |
| Press of play to first frame | No worse than the reference |
| App memory while browsing | No worse than the reference |
| App CPU during direct play | No worse than the reference |
| Test files that play without transcoding | No fewer than the reference |
| Server requests to load the home page | No more than the reference |
| Stutters while scrolling a row ([how to measure](android-tv/performance.md#measuring-smoothness)) | None longer than one frame |
| Dropped frames during playback | 0 in a 10 min 4K sample |

## Key decisions

Decisions that shape the whole project. Each component's doc lists its own.

| Decision | Buys | Costs |
| --- | --- | --- |
| Rust core, not Kotlin Multiplatform | One native library for Kotlin and C++; no GC; predictable memory | UniFFI for Kotlin and CXX-Qt for QML to maintain; cargo-ndk in the Android build; no official Jellyfin Rust SDK |
| A separate UI per platform | The lightest UI on each device | Three UIs to keep in step |
| View models per platform, not in the core | The core knows no pages; page state never crosses between languages | Thin screen logic written twice, in Kotlin and Rust |
| UI code never calls the UniFFI bindings; a thin Kotlin library wraps them | Idiomatic Kotlin in the UI; conversion kept off the UI thread in one place | One more layer on Android |
| Each platform's Rust crate lives in its folder | Work on one platform stays in one folder | Rust in three places; one Cargo workspace at the repo root ties them together |
| Desktop ships macOS and Wayland first | Only code that can be run and tested gets written | Windows and X11 users wait |

## Repository layout

One Cargo workspace at the root covers every Rust crate, so `cargo test` and `cargo clippy` run over all of them. Gradle builds the Android apps and calls cargo-ndk for `ephyra-ffi-kotlin`; CMake builds the desktop app and calls Cargo for `ephyra-desktop`, which pulls in `ephyra-player`.

```text
ephyra/
├─ Cargo.toml               Cargo workspace: every Rust crate below
├─ core/                    Rust core (ephyra-core)
├─ android/                 Gradle build
│  ├─ shared/               Android shared layer (Kotlin library, ephyra-ffi-kotlin)
│  ├─ app-tv/               Android TV UI
│  ├─ app-mobile/           Android mobile UI
│  └─ release/              Scripts that build and sign both apps here, as stable or nightly
├─ desktop/                 CMake build
│  ├─ ui/                   Desktop UI (QML, ephyra-desktop, main.cpp)
│  └─ player/               Desktop player (ephyra-player)
├─ mock-server/             A made-up Jellyfin server, to run and measure the apps with (Python)
├─ docs/                    this file, and one folder per component
└─ .github/workflows/       CI: on every push that is not only about docs, all tests, clippy and lint, and the release builds of both Android apps. On a version tag, a draft release with both apps, signed. Once a day, the nightly
```
