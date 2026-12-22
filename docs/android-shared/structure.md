# Android shared layer: structure

**Read when:** changing anything in `android/shared/`, or adding something both Android apps need.
**Covers:** the Kotlin binding crate, the core library, view models, the ExoPlayer backend, networking, images, logging and storage on Android.
**Project overview:** [structure.md](../structure.md). **Contracts it implements:** [Rust core](../core/structure.md).

Connects the core to Android, once, for both the TV and mobile apps. It holds no screens.

| Part | Language | Does |
| --- | --- | --- |
| `ephyra-ffi-kotlin` | Rust | The binding crate. Mostly packaging: builds the Android native library, turns on the core's `uniffi` feature so UniFFI generates Kotlin for the core's own types, and holds Android-only glue such as the Logcat sink |
| [Core library](#core-library) | Kotlin | Wraps the generated bindings in idiomatic Kotlin |
| [View models](../structure.md#screen-logic) | Kotlin | One ViewModel per screen, used by both apps |
| ExoPlayer backend | Kotlin | Implements `PlayerBackend` with Media3 ExoPlayer |
| Capability probe | Kotlin | Reports what the device can decode, once at start-up |
| Token store | Kotlin | Implements `SecretStore` with the Android Keystore |
| Image loading | Kotlin | Coil, set up once for both apps |

## Core library

The only Kotlin code that calls the generated UniFFI bindings. View models see a `Flow`, suspend functions and plain data classes, never a UniFFI handle.

```kotlin
class Library(
    private val core: CoreLibrary,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    fun find(query: Query): Flow<Page> = flow {
        core.cached(query)?.let { emit(it) }
        emit(core.find(query))
    }.distinctUntilChanged().flowOn(background)
}
```

- **Off the UI thread.** UniFFI converts a result on the thread that awaits it, so the library awaits on a background dispatcher.
- **Unchanged data is sent once.** A page redraws only if the server's answer differs from the stored one.
- **No cache rules.** Those are [the core's](../core/structure.md#caching).
- View models collect in `viewModelScope`. Clearing a view model cancels the collection and drops the core's handles, which stops the work.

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

- Coil works with both Views (TV) and Compose (mobile) and decodes at view size. Its disk and memory caches are used, with size limits set after measuring on the TV.
- Provisional limit, to adjust after measuring on the TV: at most two full-screen backdrops in memory.

## Logging

| Source | Bridge into [the core's log](../core/structure.md#logging) |
| --- | --- |
| Kotlin | A small `Log` object calls an exported `log(level, target, message)`; checks the level before crossing into Rust |
| ExoPlayer | Media3's replaceable logger, sent to the Kotlin `Log` object |
| Kotlin crashes | An uncaught exception handler logs the exception and waits for the log to reach disk, then lets the app crash as usual |

## Storage

- Access token: Android Keystore.
- Device-only settings, such as TV refresh-rate switching: DataStore.
