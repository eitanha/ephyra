# Jellyfin client: plan

**Read when:** choosing what to work on next, or before relying on a value marked provisional elsewhere.
**Covers:** current status, what is waiting on the owner, scope of the first release, build order, CI setup order, test environments and open questions.
**Not here:** how the system is built ([structure.md](structure.md)) or coding rules ([common conventions](common/conventions.md)).

## Status

- No code yet. Coding starts once the owner approves the structure docs.
- Waiting on the owner:
  - Approval of the structure docs.
  - The TV's model, chip, RAM and Android version.
  - Access to the owner's laptop, needed for Android device testing.

## First release scope

- **In:** Android TV, Android phone, desktop (Windows, macOS, Linux); browse, search, details, playback with progress sync, settings, sign-in.
- **Out:** iOS, a web client, offline downloads, live TV, casting.

## Build order

The Rust core and the desktop app come first because both can be built and tested in the cloud. Android follows once a real device is reachable. The core is still designed for the weak TV from the first commit.

1. **Core skeleton:** workspace, `jf-api-models`, sign-in, home and library calls, SQLite store, `jf-cli`, recorded-response tests.
2. **Playback in core:** capabilities, device profile, play decision, `PlaybackSession`, progress reports.
3. **Desktop video spike per OS,** Wayland first because it is the riskiest: a small app that opens the window, plays a sample clip and draws a translucent QML bar over it ([desktop glue](desktop-glue/structure.md)).
4. **Desktop app:** Desktop bridge, then Desktop UI screens.
5. **Android bindings:** `jf-ffi-kotlin`, the Android shared layer.
6. **TV app,** once the owner's laptop and TV are reachable.
7. **Phone app.**
8. **Hardening:** benchmarks on the real TV, budgets tightened, release builds.

## CI setup order

Jobs are defined in [common conventions](common/conventions.md#ci-checks); they are set up in this order: 1 Core, 2 Desktop, 3 Licenses, 4 Core for Android, 5 Android, 6 Benchmarks. Jobs 4 and 5 start with the Android work.

## Test environments

- **Cloud:** Rust core and desktop builds and tests. No Android emulator (no KVM), and Google's Android SDK host is blocked.
- **Android options:** Robolectric and screenshot tests if the SDK host is allowed, or Firebase Test Lab with the owner's Google Cloud project. Not decided.
- **Wayland:** checked on a test machine with GNOME and KDE.
- **Release benchmarks:** on the real TV, before each release; results in `docs/benchmarks/`.

## Provisional values

Tighten these once the TV model is known:

- App budgets in [structure.md](structure.md#performance-budgets) and component budgets in each component's `structure.md`.
- TV hardware assumption in [Android TV UI conventions](android-tv-ui/conventions.md): 32-bit, slow quad-core chip, old GPU, about 1 GB RAM.
- Page sizes in the [Rust core](rust-core/structure.md): 20 items per home row, 60 per library grid page.

## Open questions

| Question | Affects |
| --- | --- |
| Which TV model, chip, RAM and Android version | Budgets, lowest Android version, frame-rate matching |
| Oldest Jellyfin server version to support | Rust core |
| Jellyfin WebSocket for live updates, or refresh when a screen opens | Rust core |
| Offline downloads: in a later release, and how they fit the store | Rust core, Android phone UI |
| Chromecast sending | Android phone UI |
| libass add-on so styled ASS subtitles play without a server transcode | Android shared layer |
| A libmpv backend on Android for files ExoPlayer can't play | Android shared layer |
| Pinning CXX-Qt per release | Desktop bridge |
| Which mpv settings to expose beyond quality, audio and subtitles | Desktop bridge, Desktop UI |
| Wayland compositors to support beyond GNOME and KDE | Desktop glue |
| Keep the X11 fallback without a compositing manager, or require one | Desktop glue |
| A larger 10-foot layout for couch use in the first release | Desktop UI |
| A light theme | Desktop UI |
