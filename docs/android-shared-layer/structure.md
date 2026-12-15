# Android shared layer: structure

**Read when:** before changing `core/crates/jf-ffi-kotlin`, `android/shared` or the Android build setup.
**Covers:** the UniFFI crate, the `:shared` module's packages, how Kotlin reaches the core, how core state becomes UI state, the ExoPlayer backend, the capability probe, images and memory.
**Not here:** rules ([conventions.md](conventions.md)); call shapes, errors and the `PlayerBackend` contract ([docs/structure.md](../structure.md)); screens ([Android TV UI](../android-tv-ui/structure.md), [Android phone UI](../android-phone-ui/structure.md)).

The layer holds no Jellyfin rules. It connects the Rust core to Android, plays video with Media3 and turns core state into UI state, so the two apps differ only in their screens.

## Files

```text
core/crates/jf-ffi-kotlin/       UniFFI crate, builds libjf.so
android/
├─ settings.gradle.kts           the Gradle build for all Android modules
├─ gradle/libs.versions.toml     version catalog
├─ build-logic/                  convention plugins
└─ shared/                       the :shared library module
```

| Package in `:shared` | Holds | Used by |
| --- | --- | --- |
| `<root>.core` | Generated UniFFI bindings and `CoreProvider`, which creates the one `Client` | Both apps |
| `<root>.player` | Media3 wrapper that implements `PlayerBackend` | Both apps |
| `<root>.capabilities` | Decoder, HDR and audio passthrough probing | The core, at start-up |
| `<root>.presentation.<feature>` | ViewModels and UI models for home, library, details and player | Both apps |
| `<root>.images` | Coil image loader setup | Both apps |
| `<root>.secrets` | Keystore-backed token store behind the core's `SecretStore` | The core |
| `<root>.logging` | Bridge from core logs to Logcat | Both apps |
| `<root>.di` | `AppGraph`: builds and holds the long-lived shared objects; each app wraps it in its own graph | Both apps |

**UI model:** an immutable value built off the main thread for drawing one item, such as `HomeRowUi`, with display strings already formatted.

## How Kotlin reaches the core

- **Build:** `cargo-ndk` builds `jf-ffi-kotlin` for arm64-v8a and armeabi-v7a, and x86\_64 for the emulator in debug builds only. A Gradle task runs the UniFFI generator and places the libraries in the module's `jniLibs`.
- **Call cost:** the generated Kotlin loads the library through JNA, so each call costs more than hand-written JNI.
- **One client:** `CoreProvider` creates the `Client` once in `Application.onCreate`, handing it the token store and the probed capabilities. `Client::new` returns at once.
- **Calls from Rust into Kotlin:** only `PlayerBackend` and `SecretStore`, both implemented in Kotlin. Both return at once and post real work to their own thread.

## From core state to screens

1. A ViewModel opens a core subscription in `viewModelScope` and awaits `next()` in a loop: `flow { while (true) emit(sub.next() ?: break) }`.
2. Each domain record is mapped to a UI model on `Dispatchers.Default`.
3. The ViewModel publishes a `StateFlow` of that UI state.
4. The apps collect it on their main thread (see each app's `structure.md`).

Leaving a screen cancels `viewModelScope`; UniFFI drops the Rust future, which cancels the HTTP request. Core errors arrive as a sealed `CoreException` with one subclass per `CoreError` variant; ViewModels turn it into an error UI state. `CancellationException` is never treated as an error.

## Player

The player wrapper opens the URL the core chose and reports what happens; it makes no playback decisions.

- **Lifetime:** at most one ExoPlayer at a time, owned by the one wrapper from `AppGraph`: created when a playback screen opens, reused for every item played there, released when the screen closes or background audio stops.
- **Threads:** `PlayerBackend` calls are posted to ExoPlayer's application thread.
- **Decoding:** hardware decoders through MediaCodec. Media3's FFmpeg extension decodes only audio formats the device lacks.
- **TV extras:** tunneled playback where supported, audio passthrough, and a buffer byte target below Media3's default, set from TV measurements.
- **Events:** position goes to the core at most once a second. Seek bars read position from the player.
- **Media session:** a Media3 media session gives the phone notification, lock screen and background audio controls, and gives the TV remote media keys.
- **Surface:** a `SurfaceView`, never a `TextureView`, so the system compositor shows it without an extra copy.

## Capability probe

Runs once at start-up and hands the core one `Capabilities` record.

| What | Read from |
| --- | --- |
| Hardware video decoders, profiles, levels and maximum sizes | `MediaCodecList`, hardware-accelerated decoders only |
| HDR formats | The display's HDR capabilities |
| Refresh rates for frame-rate matching on the TV | The display's supported modes |
| Audio passthrough formats such as AC3, E-AC3 and DTS | Media3's audio capabilities, refreshed when the audio output changes |
| Subtitle formats the player can draw | Fixed list for the Media3 version in use |

## Images and memory

- **Loader:** one Coil 3 image loader for the app. Every request carries the slot's pixel size.
- **Memory cache:** sized as a share of the app's memory class, smaller on the TV, with RGB\_565 allowed for TV posters.
- **Low memory:** on `onTrimMemory`, the layer clears Coil's memory cache and asks the core to drop its in-memory caches.
