# Jellyfin client architecture: Android shared layer

*Dec 15, 2026*

The Android shared layer is what you've called the Kotlin core: the Android library that both the TV and the phone app build on. It holds no Jellyfin rules of its own. It connects the Rust core to Android, plays video with Media3 and turns core state into UI state, so the two apps differ only in their screens. It is one component of the [high-level architecture](../architecture.md), and its coding rules are in the [Android shared layer tab](../conventions/android-shared-layer.md) of the coding conventions.

## What it contains

| Package | Holds | Used by |
| --- | --- | --- |
| `<root>.core` | Generated UniFFI bindings and `CoreProvider`, which creates the one `Client` | Both apps |
| `<root>.player` | Media3 wrapper that implements the core's `PlayerBackend` | Both apps |
| `<root>.capabilities` | Decoder, HDR and audio passthrough probing | The core, at start-up |
| `<root>.presentation.<feature>` | ViewModels and immutable UI models for home, library, details and player | Both apps |
| `<root>.images` | Coil image loader setup | Both apps |
| `<root>.secrets` | Keystore-backed token store behind the core's `SecretStore` | The core |
| `<root>.logging` | Bridge from core logs to Logcat | Both apps |

On the Rust side, `core/crates/jf-ffi-kotlin` is the UniFFI facade that builds `libjf.so`. It converts types and forwards calls, and holds no logic.

## How Kotlin reaches the core

- **Build:** `cargo-ndk` builds `jf-ffi-kotlin` for arm64-v8a and armeabi-v7a, and x86\_64 for the emulator in debug builds only. A Gradle task runs the UniFFI generator and places the libraries in the module's `jniLibs`.
- **Call cost:** the generated Kotlin loads the library through JNA, so each call costs more than hand-written JNI. That is one more reason the core offers one call per screen.
- **One client:** `CoreProvider` creates the `Client` once in `Application.onCreate`, handing it the token store and the probed capabilities. `Client::new` returns at once, so start-up never blocks.
- **Calls from Rust into Kotlin:** only two, both foreign traits implemented in Kotlin: `PlayerBackend` and `SecretStore`. Both return at once and post any real work to their own thread.

## From core state to screens

1. A ViewModel in `<root>.presentation` opens a core subscription in `viewModelScope` and awaits `next()` in a loop.
2. Each new domain record is mapped to an immutable UI model on `Dispatchers.Default`, with display strings already formatted.
3. The ViewModel publishes a `StateFlow` of that UI state.
4. The TV app collects it in Fragments with `repeatOnLifecycle`; the phone app uses `collectAsStateWithLifecycle`.

Leaving a screen cancels `viewModelScope`, and UniFFI drops the Rust future with it, which cancels the HTTP request. Core errors arrive as a sealed `CoreException`, which ViewModels turn into an error state; cancellation is never caught as an error.

## Player

The player wrapper opens the URL the core chose and reports what happens; it makes no playback decisions.

- **Lifetime:** one ExoPlayer instance per playback screen, released when the screen closes, so decoder memory is freed while browsing.
- **Decoding:** hardware decoders through MediaCodec. Media3's FFmpeg extension decodes only audio formats the device lacks, which is far cheaper than a server transcode.
- **TV extras:** tunneled playback on TVs that support it, and a lower buffer byte target than Media3's default, set after measuring on the TV.
- **Events:** position goes to the core at most once a second for progress reports. Seek bars read position straight from the player.
- **Media session:** a Media3 media session gives the phone its notification and lock screen controls, and gives the TV remote media keys.
- **Surface:** a `SurfaceView`, never a `TextureView`, because the system compositor can show it without an extra copy.

## Capabilities probe

The probe runs once at start-up and hands the core one `Capabilities` record; the core builds the device profile from it.

| What | Read from |
| --- | --- |
| Hardware video decoders, profiles, levels and maximum sizes | `MediaCodecList`, keeping only hardware-accelerated decoders |
| HDR formats | The display's HDR capabilities |
| Refresh rates for frame-rate matching on the TV | The display's supported modes |
| Audio passthrough formats such as AC3, E-AC3 and DTS | Media3's audio capabilities, refreshed when the audio output changes |
| Subtitle formats the player can draw | Fixed list for the Media3 version in use |

## Images and memory

- **Loader:** one Coil 3 image loader for the app. Every request carries the slot's pixel size, so nothing decodes larger than it is shown.
- **Memory cache:** sized as a share of the app's memory class, smaller on the TV, with RGB\_565 allowed for TV posters.
- **Low memory:** on `onTrimMemory`, the module clears Coil's memory cache and asks the core to drop its in-memory caches.

## Testing

- **ViewModels:** JVM unit tests against fakes of the generated interfaces, with no native library loaded.
- **Bridge:** one instrumented test makes a real call through `libjf.so` on an emulator or device.
- **Benchmark:** a Kotlin-side FFI round trip, run with the Android benchmarks.

## Open questions

- The lowest Android version to support, set once the TV's version is known.
- Whether to add a libass add-on so styled ASS subtitles play without a server transcode.
- Whether to add a libmpv backend on Android for files ExoPlayer can't play.
