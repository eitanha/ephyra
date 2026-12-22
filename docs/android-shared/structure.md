# Android shared layer: structure

**Read when:** changing anything in `android/shared/`, or adding something both Android apps need.
**Covers:** the Kotlin binding crate, view models, the ExoPlayer backend, networking, images, logging and storage on Android.
**Project overview:** [structure.md](../structure.md). **Contracts it implements:** [Rust core](../core/structure.md).

Connects the core to Android, once, for both the TV and mobile apps. It holds no screens.

| Part | Language | Does |
| --- | --- | --- |
| `ephyra-ffi-kotlin` | Rust | The binding crate. Mostly packaging: builds the Android native library, turns on the core's `uniffi` feature so UniFFI generates Kotlin for the core's own types, and holds Android-only glue such as the Logcat sink |
| [View models](../structure.md#screen-logic) | Kotlin | One ViewModel per screen, used by both apps |
| ExoPlayer backend | Kotlin | Implements `PlayerBackend` with Media3 ExoPlayer |
| Capability probe | Kotlin | Reports what the device can decode, once at start-up |
| Token store | Kotlin | Implements `SecretStore` with the Android Keystore |
| Image loading | Kotlin | Coil, set up once for both apps |

## Core calls to screen state

- ViewModels await core calls in `viewModelScope`; coroutines resume on the main thread.
- Subscriptions are wrapped as a Kotlin `Flow` the screen collects.
- When a ViewModel is cleared, its scope is cancelled and the core's handles are dropped, which stops the work.

## Player

- Decoding is MediaCodec hardware.
- ExoPlayer is used only on its own thread, the main thread. The core calls `PlayerBackend` from its own threads, so the backend posts each call to the main thread and returns at once.
- ExoPlayer's listener, on the main thread, calls a core function that only queues the event.

## Network

- ExoPlayer and Coil share one OkHttp client, set up with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any.
- Cleartext traffic is enabled, so ExoPlayer and Coil can reach plain-HTTP home servers. The core's own networking does not use this setting.
- The layer tells the core when the network changes.
- Recent Android versions ask the user for permission to reach the local network; server discovery and home addresses need it.

## Images

- Coil works with both Views (TV) and Compose (mobile) and decodes at view size.
- Compressed files are cached on disk; decoded pixels in memory, only for images on or near the screen. Scrolling back re-decodes from disk without a network request.
- Cache entries use the [core's cache key](../core/structure.md#image-urls), not the URL, so switching server address downloads nothing again.
- Provisional limits, to adjust after measuring on the TV: memory cache 20–30 MB on TV; disk cache 100–200 MB, least recently used files removed first; at most two full-screen backdrops in memory.

## Logging

| Source | Bridge into [the core's log](../core/structure.md#logging) |
| --- | --- |
| Kotlin | A small `Log` object calls an exported `log(level, target, message)`; checks the level before crossing into Rust |
| ExoPlayer | Media3's replaceable logger, sent to the Kotlin `Log` object |

## Storage

- Access token: Android Keystore.
- Device-only settings, such as TV refresh-rate switching: DataStore.
