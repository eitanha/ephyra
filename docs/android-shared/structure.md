# Android shared layer: structure

**Read when:** changing anything in `android/shared/`, or adding something both Android apps need.
**Covers:** the Kotlin binding crate, the core library, view models, the ExoPlayer backend, networking, images, logging and storage on Android.
**Project overview:** [structure.md](../structure.md). **Contracts it implements:** [Rust core](../core/structure.md).

Connects the core to Android, once, for both the TV and mobile apps. It holds no screens.

| Part | Language | Does |
| --- | --- | --- |
| `ephyra-ffi-kotlin` | Rust | The binding crate. Mostly packaging: builds the Android native library, turns on the core's `uniffi` feature so UniFFI generates Kotlin for the core's own types, and holds Android-only glue such as writing to Logcat in development builds |
| [Core library](#core-library) | Kotlin | Wraps the generated bindings in idiomatic Kotlin |
| [View models](../structure.md#screen-logic) | Kotlin | One ViewModel per screen, used by both apps |
| ExoPlayer backend | Kotlin | Implements `PlayerBackend` with Media3 ExoPlayer |
| Capability probe | Kotlin | Answers `capabilities()` [before each playback](../core/structure.md#the-player): what the device, and the screen or sound system connected to it, can play now |
| Token store | Kotlin | Implements `SecretStore` with the Android Keystore |
| Image loading | Kotlin | Coil, set up once for both apps |

## Core library

The only Kotlin code that calls the generated UniFFI bindings. View models see a `Flow`, suspend functions and plain data classes, never a UniFFI handle.

```kotlin
class Library(
    private val core: CoreLibraryInterface,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    fun find(query: Query, limit: Int = 100): Flow<List<Item>> = flow {
        while (true) {
            val version = core.version()

            core.cached(query, limit.toUInt())?.let { emit(it) }
            emit(core.find(query, limit.toUInt()))

            core.waitForChange(since = version)
        }
    }.distinctUntilChanged().flowOn(background)

    fun details(id: ItemId): Flow<Details> = flow {
        while (true) {
            val version = core.version()

            core.cachedDetails(id)?.let { emit(it) }
            emit(core.details(id))

            core.waitForChange(since = version)
        }
    }.distinctUntilChanged().flowOn(background)

    suspend fun mark(id: ItemId, mark: Mark) = core.mark(id, mark)
}
```

A page asks for what it wants, and gets every update by itself:

```kotlin
class SeasonViewModel(library: Library, season: ItemId) : ViewModel() {
    private val query = Query.Items(Filter(kinds = listOf(Kind.EPISODE), parent = season, sort = Sort.NAME))

    val episodes = library.find(query)
        .asUiState(viewModelScope)
}
```

`asUiState` is the one place that turns a failed load into something the page can show. Without it, the error is caught nowhere and the app crashes.

```kotlin
/** What a page shows. Loading means it has neither yet */
data class UiState<T>(val value: T? = null, val error: CoreException? = null)

/** Keeps the last value on the page when something goes wrong */
fun <T> Flow<T>.asUiState(scope: CoroutineScope): StateFlow<UiState<T>> {
    var last: T? = null

    return onEach { last = it }
        .map { UiState(value = it) }
        .catch { error ->
            if (error !is CoreException) throw error
            emit(UiState(last, error))
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(), UiState())
}
```

- **A new page is a new `Query`,** not a new function, so no page writes this loop itself.
- **Takes the interface UniFFI generates** for the core's `client::Library`, so a test passes a fake.
- **Off the UI thread.** UniFFI converts a result on the thread that awaits it, so the library awaits on a background dispatcher.
- **Stays open** for [live changes](../core/structure.md#live-changes). The page collects the state with `repeatOnLifecycle`, so it stops when the page is hidden and starts again when it is shown. The view model keeps the last value meanwhile.
- **After an error the page keeps what it shows,** and asks again the next time it is shown.
- **Only `CoreException` is caught.** Anything else is a bug, and still crashes.
- **A command's error is caught where it is called,** since it belongs to a button, not to the page's data.
- **Unchanged data is sent once,** so a page redraws only if its content differs.
- **No cache rules.** Those are [the core's](../core/structure.md#caching).
- **Sessions are closed by hand.** The layer calls `session.close()` when the user switches or signs out. Otherwise its connection stays open until the garbage collector frees the session.
- Clearing a view model cancels its `viewModelScope`, which [stops its reads and lets its commands finish](../core/structure.md#calls-that-stop).

### Big lists

A list that can be longer than 100 items uses a `GrowingList`, which [asks for a longer list](../core/structure.md#big-lists) as the user scrolls:

```kotlin
/** A list that gets longer as the user scrolls */
@OptIn(ExperimentalCoroutinesApi::class)
class GrowingList(library: Library, query: Query, scope: CoroutineScope) {
    private val limit = MutableStateFlow(100)

    val items: StateFlow<UiState<List<Item>>> = limit
        .flatMapLatest { library.find(query, it) }
        .asUiState(scope)

    /** Called when the user nears the end */
    fun more() {
        val isFull = items.value.value?.size == limit.value
        if (isFull) limit.value *= 2
    }
}
```

```kotlin
class MoviesViewModel(library: Library) : ViewModel() {
    private val query = Query.Items(Filter(kinds = listOf(Kind.MOVIE), sort = Sort.NAME))

    val movies = GrowingList(library, query, viewModelScope)
}
```

- **The page calls `more()` whenever the user is near the end.** Calling it many times is harmless: it does nothing until the longer list has arrived, or when there is no more.
- **What is on screen stays** while the longer list loads.

## Player

- Decoding is MediaCodec hardware.
- ExoPlayer is used only on its own thread, the main thread. The core calls `PlayerBackend` from its own threads, so the backend posts each call to the main thread and returns at once. `capabilities()` is the exception: it answers from the decoder list, without the main thread.
- ExoPlayer's listener, on the main thread, sends each event with the `PlayerEventSender` it got with the stream, which only queues it.
- The UI plays, pauses and seeks on ExoPlayer directly.

## Network

- ExoPlayer and Coil share one OkHttp client, set up with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any.
- Cleartext traffic is enabled, so ExoPlayer and Coil can reach plain-HTTP home servers. The core's own networking does not use this setting.
- The layer calls the core's [`reconnect()`](../core/structure.md#client-and-session) when the network changes and when the app becomes visible again.
- Recent Android versions ask the user for permission to reach the local network; server discovery and home addresses need it.

## Images

- **Cached by `Image` and width,** never by URL. Coil asks the core for the [URL](../core/structure.md#image-urls) only when a picture is in neither of its caches, off the main thread.
- Coil works with both Views (TV) and Compose (mobile) and decodes at view size. Its disk and memory caches are used, with size limits set after measuring on the TV.
- Provisional limit, to adjust after measuring on the TV: at most two full-screen backdrops in memory.

## Logging

| Source | Bridge into [the core's log](../core/structure.md#logging) |
| --- | --- |
| Kotlin | A small `Log` object calls an exported `log(level, target, message)`; checks the level before crossing into Rust |
| ExoPlayer | Media3's replaceable logger, sent to the Kotlin `Log` object |
| Kotlin crashes | An uncaught exception handler logs the exception, then lets the app crash as usual |

## Storage

- Access token: Android Keystore.
- **[Device id](../core/structure.md#device-id):** `ANDROID_ID`, which survives reinstalling the app. Builds signed with the same key share it, so a test build that runs next to the released app is signed with another key.
- App settings, such as TV refresh-rate switching: DataStore.
