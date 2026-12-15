# ADR 0001: desktop UI framework and video path

**Read when:** before proposing a change to the desktop UI toolkit, the desktop video path or the desktop language bindings.
**Covers:** why the desktop app uses Qt 6 + QML with mpv in its own native window, the options considered and what the choice costs.
**Not here:** how the desktop components are built ([Desktop glue](../desktop-glue/structure.md), [Desktop bridge](../desktop-bridge/structure.md), [Desktop UI](../desktop-ui/structure.md)).

**Status:** accepted.

## Context

- The desktop app runs on Windows, macOS and Linux (X11 and Wayland) over the shared Rust core.
- Ranked requirements: mpv-quality playback (hardware decoding, every subtitle format, passthrough, HDR) with UI drawn over the video; low RAM and CPU; a clean call path to the Rust core; similar polish on all three systems; healthy licensing and maintainers.
- libmpv's embedding API (`render.h`) draws only through OpenGL or a slow software path and does not use mpv's `gpu-next` renderer. Upstream has no Vulkan or `gpu-next` embedding API as of Dec 2026 (mpv #18343 open, #16818 closed, #18607 open).
- Jellyfin's own desktop rewrite moved from libmpv embedding to standalone mpv for `gpu-next` and native HDR.
- No published benchmark compares these frameworks with video playing; RAM figures below are idle or hello-world numbers from single tests.

## Options

### UI framework

| Framework | Video | Idle RAM (rough) | Rust link | Verdict |
| --- | --- | --- | --- | --- |
| Qt 6 + QML | libmpv embedding proven (Haruna, Jellyfin Desktop 2.0); native window possible | Low, native code | CXX-Qt 0.10, pre-1.0 | Chosen |
| Flutter + media\_kit | libmpv to Flutter texture (Fladder ships on it) | About 25 to 35 MB | flutter\_rust\_bridge 2.x | Rejected: Dart runtime, new desktop renderer, player library rests on about two maintainers |
| Slint | No video element; mpv bridge only as a proof of concept | Low | Native Rust | Rejected: video path would be built from scratch |
| egui | mpv draws into egui's GL frame | About 140 to 190 MB | Native Rust | Rejected: polished animated UI is heavy custom work; slows on large element counts |
| Avalonia 12 | libmpv control, copies frames on macOS | Unclear | C ABI, plus .NET runtime | Rejected: second runtime; Wayland not generally available |
| Compose Desktop | No GPU texture API for video | About 100 MB (JVM) | UniFFI | Rejected: no video path |
| GTK4 | GStreamer zero-copy on Linux | 33 to 100+ MB | gtk4-rs | Rejected: weak on Windows and macOS |
| Iced | mpv only through a CPU copy | About 130 to 150 MB | Native Rust | Rejected: CPU copy at 4K |
| Tauri 2, Electron | HTML video or platform-limited mpv plugins | 30 to 570 MB | Native | Rejected: web engines |
| Dioxus, GPUI, Freya, Makepad, Floem, Xilem, wxWidgets, Uno, MAUI, React Native | No usable cross-platform video, or no Linux | Varies | Varies | Rejected |

### Video path

| Approach | Gains | Costs |
| --- | --- | --- |
| libmpv render API in the UI scene | UI over video is easy; one code path | OpenGL only, forcing Qt onto OpenGL; no `gpu-next`; limited HDR |
| mpv in its own native window, UI composited on top by the OS | `gpu-next`, HDR, no frame copy through the UI toolkit | One compositing backend per windowing system |
| GStreamer | Zero-copy on Linux with GTK4 | Weaker on Windows and macOS; fewer player features |
| OS players per platform | Native HDR and efficiency | Three backends; codec and subtitle gaps |
| CPU copy-back | Works with any toolkit | About 2 GB/s of copying at 4K60 |

## Decision

- Qt 6 with QML for the desktop UI, linked dynamically under LGPLv3.
- Video by libmpv with `vo=gpu-next` in its own native surface. The QML UI is a transparent window the OS composites on top: DirectComposition on Windows, Core Animation on macOS, subsurfaces on Wayland, an ARGB window on X11.
- The Rust core reached through CXX-Qt, with the player behind the core's `PlayerBackend` trait.

## Consequences

- **Gains:** mpv's best renderer and HDR on every OS; every subtitle format drawn by mpv; Qt keeps its default graphics API (Direct3D 11, Metal, Vulkan or OpenGL); no web engine.
- **More platform code:** four `VideoHost` backends, each tested on real systems.
- **Wayland risk:** mpv must render onto a surface the app provides on its own Wayland connection.
- **X11 limit:** full transparency needs a running compositing manager.
- **Resize:** a fast live resize can show one frame of mismatch between video and UI on some systems.
- **Bindings:** CXX-Qt is pre-1.0, so its version is pinned and updated by hand.
- **Licensing:** Qt is linked dynamically so users can swap it; GPL-only Qt modules are not used.
- **Languages:** C++ and QML sit beside Rust and Kotlin.

## Sources

- [Jellyfin: State of the Fin, May 2026](https://jellyfin.org/posts/state-of-the-fin-2026-05-24/)
- [Haruna 1.8](https://haruna.kde.org/blog/2026-05-18-haruna-1.8/)
- [libmpv render.h](https://upd.dev/mpv-player/mpv/raw/branch/testing_queue/libmpv/render.h)
- [mpv #18343 Vulkan render API](https://github.com/mpv-player/mpv/issues/18343), [#16818](https://github.com/mpv-player/mpv/pull/16818), [#18607](https://github.com/mpv-player/mpv/pull/18607)
- [Qt: cxx-qt vs Qt Bridge](https://www.qt.io/blog/rust-bindings-cxx-qt-vs-qt-bridge)
- [Qt open source licensing FAQ](https://www.qt.io/faq/qt-open-source-licensing)
- [Fladder 0.12.1](https://newreleases.io/project/github/DonutWare/Fladder/release/v0.12.1)
- [media\_kit health](https://issues.ecosyste.ms/hosts/GitHub/repositories/media-kit%2Fmedia-kit)
- [Slint 1.16](https://slint.dev/blog/slint-1.16-released)
- [GUI framework benchmark, Dec 2026](https://blog.zortax.de/posts/benchmarking-gui-frameworks)
- [Avalonia 12](https://avaloniaui.net/blog/avalonia-12)
- [Icefin PR #54: Vulkan gpu-next in Qt Quick](https://github.com/Stealthx3/icefin-player/pull/54)
