# Desktop framework comparison for the Jellyfin client

*Dec 15, 2026*

## Recommendation

Qt 6 with QML stays the pick, with Flutter plus media\_kit as the runner-up. No Rust-native toolkit yet embeds mpv video well on all three systems.

- **Pick: Qt 6 + QML, libmpv through MpvQt, Rust core through cxx-qt.** It is the only stack with shipping cross-platform mpv players built this way ([Haruna](https://haruna.kde.org/blog/2026-05-18-haruna-1.8/) 1.8.1, May 2026, with a Windows installer). Qt Quick draws on the GPU, the UI is native code with no web engine, and QML suits a poster-grid media UI.
- **Runner-up: Flutter + media\_kit, Rust core through flutter\_rust\_bridge.** A real cross-platform Jellyfin client, [Fladder](https://newreleases.io/project/github/DonutWare/Fladder/release/v0.12.1), ships on it for Windows, macOS and Linux. Its costs are a Dart runtime, a desktop renderer (Impeller) that only recently became the default, and a player library resting on about two maintainers.
- **Pick Slint instead** only if a pure-Rust codebase matters more than schedule. You would build the mpv-to-texture bridge yourself; the only public attempt is a proof of concept.

One limit applies to every option. libmpv's embedding API draws only through OpenGL, which on macOS is deprecated, and it does not use mpv's newer `gpu-next` renderer. Jellyfin's own desktop rewrite left that API for mpv's standalone pipeline to get `gpu-next` and native HDR ([State of the Fin, May 2026](https://jellyfin.org/posts/state-of-the-fin-2026-05-24/)). So keep the player behind an interface in the Rust core, start with embedded OpenGL rendering, and leave room for a native mpv video surface later if HDR matters.

Before committing, build a one-week prototype in Qt and Flutter: a 1,000-poster grid plus 4K HEVC playback, measured for RAM and CPU on all three systems. No published benchmark covers that workload.

## Ranked comparison

Ranked for this app: mpv-quality playback first, then low RAM and CPU, then a Rust core, then polish on all three systems. RAM figures are idle or hello-world numbers from single tests, so treat them as rough.

| # | Framework | Video embedding | Idle RAM (rough) | Rust core link | macOS | Real media apps |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Qt 6 + QML | libmpv via MpvQt, proven | Low; native code | cxx-qt 0.10, pre-1.0 | Good, but UI forced to OpenGL | Haruna, Jellyfin Desktop 2.0 |
| 2 | Flutter + media\_kit | libmpv to Flutter texture, proven | About 25–35 MB hello world | flutter\_rust\_bridge 2.x, mature | Good; widgets not native | Fladder (Jellyfin client) |
| 3 | Slint | DIY GL texture bridge; no production use | Low; vendor claims only | Native Rust | OK; OpenGL needed for mpv | None |
| 4 | egui (glow) | mpv draws into egui GL, easy | About 140–190 MB with GPU driver | Native Rust | OK; deprecated OpenGL | Cinebox, small players |
| 5 | Avalonia 12 (.NET) | libmpv control, zero-copy on Win/Linux | Unclear; one 20 MB AOT claim | C ABI; two runtimes | Good; copies frames | None found at scale |
| 6 | Compose Desktop | No texture API; vlcj or Nucleus player | About 100 MB at start (JVM) | UniFFI Kotlin (JNA) | Good | None with mpv |
| 7 | GTK4 (gtk4-rs) | GStreamer zero-copy, or mpv in GLArea | 33–100+ MB | gtk4-rs, mature | Weak, non-native | Celluloid, Clapper, Delfin (Linux) |
| 8 | Iced | mpv only by CPU copy; GStreamer widget | About 130–150 MB | Native Rust | OK | COSMIC Player (GStreamer) |
| 9 | Tauri 2 | HTML video, or mpv plugin (Windows only) | About 30–95 MB; more on Windows | Native Rust | Good (WKWebView) | JellyPlayer (Linux CPU issues) |
| 10 | Electron | HTML video, or native addon | About 200–570 MB | Native addon | Good | Feishin (music) |
| 11 | Dioxus, GPUI, Freya, Makepad, Floem, Xilem | No usable cross-platform video | GPUI 20–26 MB | Native Rust | Varies | None |
| 12 | wxWidgets, Uno, MAUI, React Native | Weak video, or no Linux | Low to medium | C ABI | Varies | None |

Sources for each row are in the framework notes and the Sources list below.

## What the ranking weighs

Video decides most of the ranking, because the UI toolkit choice matters little if the player is compromised.

1. **Player quality and speed:** hardware decoding, subtitles, audio passthrough and HDR, with UI drawn over the video (controls, subtitles menu, OSD). Weighted highest.
2. **Footprint:** idle and playing RAM and CPU. Between native toolkits the gap is small (roughly 100–190 MB once a GPU driver loads); the big gap is against web engines and the JVM.
3. **Responsiveness:** smooth scrolling through large poster grids. Iced and Freya held up best in one 33,000-element test; egui and GPUI slowed sharply ([zortax, Dec 2026](https://blog.zortax.de/posts/benchmarking-gui-frameworks)).
4. **Rust core:** how cleanly the UI can call the shared Rust library.
5. **Cross-platform quality:** Windows, macOS and Linux (X11 and Wayland) at similar polish.
6. **Licensing, ecosystem and risk:** maintainers, release cadence, and shipping apps to learn from.

## Ways to put video in the window

libmpv's embedding API supports only OpenGL and a slow software path, so any toolkit that draws with Metal, Direct3D, Vulkan or wgpu needs a bridge ([render.h](https://upd.dev/mpv-player/mpv/raw/branch/testing_queue/libmpv/render.h)).

| Approach | How it works | Gains | Costs |
| --- | --- | --- | --- |
| libmpv render API (OpenGL) | mpv draws into a GL texture the UI composites | UI over video is easy; one code path | OpenGL only; no gpu-next; limited HDR |
| Native mpv window | mpv owns a child or separate window with gpu-next | Best quality, HDR, newest renderer | Overlays are hard; per-OS code; old wid embedding fails on Wayland |
| GStreamer | Decoder pipeline handing frames to the toolkit | Zero-copy on Linux Wayland with GTK4 | Weaker on Windows and macOS; fewer player features than mpv |
| OS players | AVFoundation, Media Foundation, GStreamer per OS | Native HDR and efficiency | Three backends; codec gaps, subtitles are yours |
| CPU copy-back | Render mpv off-screen, copy pixels into the UI | Works with any toolkit | About 2 GB/s of copying at 4K60; costs CPU |

- **Upstream status:** a Vulkan render API is requested but unanswered ([#18343](https://github.com/mpv-player/mpv/issues/18343)). A gpu-next embedding PR was closed in Nov 2026 ([#16818](https://github.com/mpv-player/mpv/pull/16818)), and an `opengl-next` proposal is still open ([#18607](https://github.com/mpv-player/mpv/pull/18607)). If one lands, wgpu toolkits such as Iced and Slint gain the most.
- **Jellyfin's choice:** its v3 desktop rewrite moved from the libmpv embedding pipeline to standalone mpv's, for `vo=gpu-next` and native HDR on Wayland, macOS and Windows. It is not yet stable ([State of the Fin, May 2026](https://jellyfin.org/posts/state-of-the-fin-2026-05-24/)).
- **How hard leaving OpenGL is:** the Icefin fork built a Vulkan gpu-next path into Qt Quick, but needed a patched libmpv, gave up zero-copy decode and needed an NVIDIA workaround ([Icefin PR #54](https://github.com/Stealthx3/icefin-player/pull/54)).

## Framework notes

### Qt 6 + QML

- **Video:** KDE's MpvQt renders libmpv inside Qt Quick, used by [Haruna](https://haruna.kde.org/blog/2026-05-18-haruna-1.8/) and Jellyfin Desktop 2.0. Qt Quick normally draws through Direct3D, Metal or Vulkan, but mpv needs it switched to OpenGL ([QQuickFramebufferObject](https://doc.qt.io/qt-6/qquickframebufferobject.html)).
- **Footprint:** a minimal QML app used 13.2 MB on Windows in one [small test](https://anthonytietjen.blogspot.com/2025/03/comparing-file-size-and-memory.html). Jellyfin Desktop's memory is not representative, because its UI is a Chromium web view, not QML.
- **Rust:** [cxx-qt](https://github.com/KDAB/cxx-qt/releases) from KDAB is at 0.10, used in KDE's own Rust guide. The Qt Company's [Qt Bridge for Rust](https://www.qt.io/blog/rust-bindings-cxx-qt-vs-qt-bridge) is a technology preview. qmetaobject-rs is only passively maintained.
- **Licensing:** LGPLv3: link Qt dynamically and let users swap in a modified Qt. Some modules are GPL-only, and app stores can be awkward ([Qt FAQ](https://www.qt.io/faq/qt-open-source-licensing)).
- **Risks:** pre-1.0 Rust bindings, C++ build complexity, and OpenGL on macOS. Jellyfin itself left Qt for CEF in its rewrite, but that replaced a web-view UI, not a QML one.

### Flutter + media\_kit

- **Video:** [media\_kit](https://pub.dev/documentation/media_kit/latest/) wraps libmpv and feeds frames to Flutter textures with hardware decoding on by default. I could not confirm from primary docs whether each platform's texture path is zero-copy.
- **Health:** 105 merged PRs in the past year, but work rests on about two maintainers ([ecosyste.ms](https://issues.ecosyste.ms/hosts/GitHub/repositories/media-kit%2Fmedia-kit)).
- **Rendering:** Impeller became the desktop default in [Flutter 3.47](https://flutter.dev/blog/whats-new-in-flutter-3-47). Fladder 0.12.1 still fixed Impeller and Nvidia issues on Linux in Nov 2026.
- **Footprint and Rust:** a release counter app used about 24–33 MB on Windows ([flutter#148641](https://github.com/flutter/flutter/issues/148641)). [flutter\_rust\_bridge](https://pub.dev/packages/flutter_rust_bridge) 2.12 is mature. License BSD.

### Slint

- **Video:** no video element. Examples cover GStreamer (hardware path only on Linux), FFmpeg and an OpenGL underlay; mpv would go in through `BorrowedOpenGLTexture` ([docs](https://docs.slint.dev/latest/docs/rust/slint/struct.BorrowedOpenGLTextureBuilder)). The only mpv example, [Lumiere](https://github.com/vgarleanu/lumiere), is a proof of concept.
- **Strengths:** native Rust, small footprint, desktop gaps closing in [1.16](https://slint.dev/blog/slint-1.16-released).
- **Licensing:** GPLv3, royalty-free with attribution, or commercial.

### egui

- **Video:** on its OpenGL backend mpv draws straight into egui's frame ([egui-sharkplayer](https://docs.rs/egui-sharkplayer)); Cinebox moved from Iced to egui for this ([write-up](https://dev.to/serbyte/integrating-mpv-video-player-into-rust-based-cinebox-gui-for-cross-platform-4k-hdr-support-ic6)).
- **Limits:** immediate mode makes a polished, animated TV-style UI a lot of custom work, and it slowed badly on large element counts.

### Avalonia 12

- **Video:** [HanumanInstitute.LibMpv.Avalonia](https://feed.nuget.org/packages/HanumanInstitute.LibMpv.Avalonia) is zero-copy on Windows and Linux, copies on macOS, about 8K downloads. A native AVFoundation and Media Foundation player also exists ([MediaPlayer.Controls](https://www.nuget.org/packages/MediaPlayer.Controls)).
- **Costs:** a .NET runtime beside the Rust core; Wayland not yet generally available ([Avalonia 12](https://avaloniaui.net/blog/avalonia-12)).

### Compose Multiplatform Desktop

- **Plus:** shares composables and Kotlin with the Jetpack Compose phone app.
- **Minus:** no public API to feed GPU textures like video into Compose, and JetBrains is not working on one ([kotlinlang Slack](https://slack-chats.kotlinlang.org/t/33281994/hey-folks-i-ve-been-exploring-how-to-integrate-native-render)). Starts around 100 MB on the JVM.

### GTK4

- **Linux:** the most efficient video path of any option: GStreamer frames handed to the compositor zero-copy on Wayland ([GTK blog](https://blogs.gnome.org/gtk/2024/04/)). Delfin and Tsukimi are Rust GTK4 Jellyfin clients, both Linux-only.
- **Elsewhere:** GTK4 only began shipping in GStreamer's macOS and Windows installers in Jan 2026 ([GNOME Discourse](https://discourse.gnome.org/t/gtk4-now-available-with-gstreamer-installers-on-macos-and-windows/33534)); looks and accessibility there lag.

### Iced

- **Strong UI performance** and the COSMIC desktop as proof ([System76](https://system76.com/blog/post/cosmic-epoch-1-updates)), but it draws through wgpu, so mpv needs a CPU copy until mpv gains a Vulkan API. Still self-described as experimental; accessibility not upstream.

### Tauri 2 and Electron

- **Tauri:** lowest RAM on macOS (about 32 MB empty), but three different web engines. The mpv plugin works only on Windows ([tauri-plugin-libmpv](https://docs.rs/crate/tauri-plugin-libmpv/0.3.2/source/README.md)), and WebKitGTK on Nvidia is a known trouble spot ([Tauri docs](https://v2.tauri.app/develop/debug/linux-graphics/)).
- **Electron:** about 200–570 MB empty ([comparison](https://github-redirect.dependabot.com/ToaKraka/web-to-desktop-framework-comparison/blob/main/README.md)); consistent, but the opposite of the brief.

### Not ready or not a fit

- **Dioxus Native (Blitz):** pre-alpha by its own README. **GPUI:** tiny RAM, but video only on macOS. **Freya, Floem, Makepad, Xilem:** no cross-platform hardware video.
- **wxWidgets:** still on GTK 3, mpv embedding fails on Wayland. **Uno:** libVLC on Linux without subtitles. **MAUI, React Native:** no Linux.

## Where evidence is thin

- No benchmark compares these frameworks on the same app while video plays. Every RAM figure here is an idle or hello-world number from one machine.
- GPU drivers add tens of MB to every GPU-drawn toolkit, which hides the differences between native options ([Slint vs egui write-up](https://dev.to/trystan_sarrade/how-i-took-my-rust-gui-from-135-mb-to-30-mb-by-ditching-the-gpu-2i7d)).
- The scroll and hover benchmark author maintains a competing toolkit.
- I could not confirm media\_kit's per-platform texture path or its HDR behaviour from primary docs.
- I could not confirm whether mpv PR #18845 (linked as the fix for gpu-next embedding) has merged.
- Jellyfin Desktop's lead developer left the Jellyfin organization in July 2026 and continues as [Jellium Desktop](https://github.com/andrewrabert/jellium-desktop/issues/609); the official repo's state after that is unclear.

## Sources

- [Jellyfin: State of the Fin, May 2026](https://jellyfin.org/posts/state-of-the-fin-2026-05-24/)
- [Jellyfin Desktop 2.0 launch](https://alternativeto.net/news/2025/12/jellyfin-desktop-2-0-launches-with-rebranding-qt-6-upgrade-and-fresh-features)
- [Haruna 1.8](https://haruna.kde.org/blog/2026-05-18-haruna-1.8/)
- [libmpv render.h](https://upd.dev/mpv-player/mpv/raw/branch/testing_queue/libmpv/render.h)
- [mpv #18343 Vulkan render API](https://github.com/mpv-player/mpv/issues/18343), [#16818](https://github.com/mpv-player/mpv/pull/16818), [#18607](https://github.com/mpv-player/mpv/pull/18607)
- [Qt: cxx-qt vs Qt Bridge](https://www.qt.io/blog/rust-bindings-cxx-qt-vs-qt-bridge)
- [Fladder 0.12.1](https://newreleases.io/project/github/DonutWare/Fladder/release/v0.12.1)
- [Flutter 3.47](https://flutter.dev/blog/whats-new-in-flutter-3-47)
- [Slint 1.16](https://slint.dev/blog/slint-1.16-released)
- [GUI framework benchmark, Dec 2026](https://blog.zortax.de/posts/benchmarking-gui-frameworks)
- [Rust UI benchmark on Windows](https://github.com/kkRelation/rust-ui-benchmark-windows)
- [Avalonia 12](https://avaloniaui.net/blog/avalonia-12)
- [Compose Multiplatform 1.13](https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html)
- [Making GTK graphics offloading work](https://blogs.gnome.org/otte/2024/04/14/making-gtk-graphics-offloading-work/)
- [Iced releases](https://github.com/iced-rs/iced/releases)
- [Zed: GPUI in its own repository](https://zed.dev/blog/gpui-own-repository)
