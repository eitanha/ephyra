# Android shared layer: structure

**Read when:** changing anything in `android/shared/`, or adding something both Android apps need.
**Covers:** the Kotlin binding crate, the core library, view models, the ExoPlayer backend, networking, images, logging and storage on Android, and the texts, the look and the list of open screens that both apps share.
**Project overview:** [structure.md](../structure.md). **Contracts it implements:** [Rust core](../core/structure.md).

Connects the core to Android, once, for both the TV and mobile apps, and has what both of them [draw and say in the same way](#what-both-apps-share). It holds no screens.

| Part | Language | Does |
| --- | --- | --- |
| `ephyra-ffi-kotlin` | Rust | The binding crate. Mostly packaging: builds the Android native library, turns on the core's `uniffi` feature so UniFFI generates Kotlin for the core's own types (from a build for the computer itself, so Kotlin alone needs no Android library), and holds Android-only glue such as writing to Logcat in development builds |
| [Core library](#core-library) | Kotlin | Wraps the generated bindings in idiomatic Kotlin |
| [View models](../structure.md#screen-logic) | Kotlin | One ViewModel per screen, used by both apps |
| [Session](#session) | Kotlin | Holds the open account, for every signed-in page |
| [ExoPlayer backend](#player) | Kotlin | Implements `PlayerBackend` with Media3 ExoPlayer |
| Capability probe | Kotlin | Answers `capabilities()` [before each playback](../core/playback.md#the-player): what the device, and the screen or sound system connected to it, can play now |
| Token store | Kotlin | Implements `SecretStore` with [an encrypted file](#storage) |
| Image loading | Kotlin | Coil, set up once for both apps |
| [Texts, look and navigation](#what-both-apps-share) | Kotlin, Compose | What the screens of both apps have in common |

## Core library

The only Kotlin code that calls the generated UniFFI bindings. View models see a `Flow`, suspend functions and plain data classes, never a UniFFI handle.

Times are a `kotlin.time.Duration`. UniFFI makes Java's out of those of the core, so what reads one of a core type calls `toKotlinDuration()` right there. Media3 counts in milliseconds, which only `player.position` and `player.seekTo(position)` in `playback/PlayerPosition.kt` know. Sizes are a `ByteSize`.

```kotlin
class Library(
    private val core: CoreLibraryInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    fun items(query: Query, limit: Int = 100): Flow<Result<List<Item>>> =
        answers(cached = { core.cachedItems(query, limit.toUInt()) }, request = { core.items(query, limit.toUInt()) })

    fun details(itemId: ItemId): Flow<Result<Details>> =
        answers(cached = { core.cachedDetails(itemId) }, request = { core.details(itemId) })

    private fun <T : Any> answers(cached: suspend () -> T?, request: suspend () -> T): Flow<Result<T>> = flow {
        var last: T? = null
        while (true) {
            val version = core.version()

            cached()?.takeIf { it != last }?.let {
                last = it
                emit(Result.success(it))
            }
            emit(resultOf(request).onSuccess { last = it })    // or the CoreException

            core.waitForChange(sinceVersion = version)
        }
    }.distinctUntilChanged().flowOn(dispatcher)
}
```

What the user changes has classes of its own beside it, and all three come from the `Session`:

```kotlin
session.marks.set(itemId, Mark.Watched(true))
session.savedTracks.choose(SelectedTrack(item, version, selection))
```

A page asks for what it wants, and gets every update by itself:

```kotlin
class SeasonViewModel(library: Library, seasonId: ItemId) : ViewModel() {
    private val query = Query.Items(Filter(kinds = listOf(Kind.EPISODE), parentId = seasonId, sort = Sort.NAME))

    val episodes = library.items(query).toUiStates()
        .stateInKeepingLast(viewModelScope)
}
```

The page shows a `UiState`. A flow that is not from the library, such as the account, ends when something goes wrong. `asUiState` catches that, and without it the app crashes.

```kotlin
/** What a page shows. Loading means it has neither yet */
data class UiState<T>(val value: T? = null, val error: CoreException? = null)

/** What went wrong comes with the last value. So one part of a page can fail, and the others go on */
fun <T> Flow<Result<T>>.toUiStates(): Flow<UiState<T>>

/** Adds the parts that belong to a value. They start again only for another value */
fun <T, R> Flow<UiState<T>>.flatMapValue(transform: (T) -> Flow<UiState<R>>): Flow<UiState<R>>

/** Holds the first value back until [load] is done with it, for 3 seconds at most. After that everything goes straight on */
fun <T : Any> Flow<UiState<T>>.awaitFirst(load: suspend (Flow<T>) -> Unit): Flow<UiState<T>>

/** Keeps the last value on the page when something goes wrong. [retries] loads once more, for "Try again" */
fun <T> Flow<UiState<T>>.stateInKeepingLast(scope: CoroutineScope, retries: Flow<Unit> = emptyFlow()): StateFlow<UiState<T>>

/** The same for a flow that ends when something goes wrong */
fun <T> Flow<T>.asUiState(scope: CoroutineScope, retries: Flow<Unit> = emptyFlow()): StateFlow<UiState<T>>
```

- **A new page is a new `Query`,** not a new function, so no page writes this loop itself.
- **Takes the interface UniFFI generates** for the core's `client::Library`, so a test passes a fake.
- **Off the UI thread.** UniFFI converts a result on the thread that awaits it, so the library awaits on a background dispatcher.
- **Stays open** for [live changes](../core/caching.md#live-changes). The page collects the state with `repeatOnLifecycle`, so it stops when the page is hidden and starts again when it is shown. The view model keeps the last value meanwhile.
- **A failed request is a value,** not the end of the flow, so the library asks again after the next change. The page keeps what it shows, and asks again the next time it is shown, when the user presses "Try again", or after the next [change in the library](../core/caching.md#live-changes). The last one is how a page without a server learns where the user left a film: the player closes after the page has asked.
- **[A page has no value until its first screen has loaded](#the-first-screen),** which `awaitFirst` sees to.
- **"Try again" is for everything on the screen.** A session has one `Retry`, and every state of a signed-in page and of the bar over it loads again when it is requested. The parts ask the same server, so they have usually failed together.
- **A page of several parts calls `toUiStates` for each part,** and `flatMapValue` for the parts that depend on another. One failed season then does not end the whole page, and an error does not make the parts below it ask again.
- **`withoutCache()` leaves out the stored answer that comes first,** for the few things that must not be old, such as which episode of a series to play. The core still does not ask twice [within 30 seconds](../core/caching.md), so only an episode watched on another device in that time is missed.
- **The stored answer comes again only when it differs** from what the flow gave last. Otherwise the notice that the server is away would go and come back with every change.
- **Only `CoreException` is caught.** Anything else is a bug, and still crashes.
- **A command's error is caught where it is called,** since it belongs to a button, not to the page's data. Only `SavedTracks.choose` logs its own, because the Details page and the player would both do just that.
- **Unchanged data is sent once,** so a page redraws only if its content differs.
- **No cache rules.** Those are [the core's](../core/caching.md).
- Clearing a view model cancels its `viewModelScope`, which [stops its reads and lets its commands finish](../core/calls.md#calls-that-stop).

### The first screen

Home, Details, Movies, TV Shows and See all show their [loading screen](../android-tv/ui-guide.md#what-a-page-shows) until everything on the screen is there, and then the page, once. Otherwise the texts would come first, and then one picture after the other. Only Details does not wait for all of it: [its top is enough](#details).

```kotlin
val home = loader.home()
    .awaitFirst { it.map(initialImages).load() }
    .stateInKeepingLast(viewModelScope, retry.requests)
```

- **The view model holds the value back,** so a page does not know about it. Without a value it shows its loading screen anyway.
- **`initialImages` says which pictures are on the screen** when the page opens. The view model gets it from the app, since each app draws its pictures at a size of its own: `FirstPictures` has one for each kind of page, and a test in each app compares its requests with the sizes of the design. A picture that cannot be loaded does not hold the page up.
- **3 seconds at most** (provisional), from when the page has its data. Then it shows with what it has, and the rest appears when it is there. One slow picture must not keep the user from playing.
- **No picture is loaded twice.** What is still loading after the 3 seconds goes on, and so does what a newer value still has. The page then waits for the same download.
- **A newer value that comes meanwhile takes the place of the first,** and the page waits for its pictures too.
- **It does not wait for a part that has failed.** The page shows at once with the other parts and what went wrong. A page that had only a problem to show waits once its first value comes.
- **Only until the page has shown something.** When the user comes back or presses "Try again", what is new goes straight to the page.

### Big lists

A list that can be longer than 100 items uses a `PaginatedItems`, which [asks for a longer list](../core/server-data.md#big-lists) as the user scrolls:

```kotlin
/** A list that gets longer as the user scrolls */
@OptIn(ExperimentalCoroutinesApi::class)
class PaginatedItems(
    library: Library,
    filter: Filter,
    scope: CoroutineScope,
    private val retry: Retry,
    initialImages: (List<Item>) -> InitialImages = { InitialImages() },
) {
    private val limit = MutableStateFlow(100)

    val items: StateFlow<UiState<List<Item>>> = limit
        .flatMapLatest { library.items(Query.Items(filter), it) }
        .toUiStates()
        .awaitFirst { it.map(initialImages).load() }
        .stateInKeepingLast(scope, retry.requests)

    /** How long the whole list is. Nothing depends on it, so a problem with it is not shown */
    val count: StateFlow<UiState<Int>> = library.count(filter).toUiStates().stateInKeepingLast(scope, retry.requests)

    /** Called when the user nears the end */
    fun loadMore() {
        val isFull = items.value.value?.size == limit.value
        if (isFull) limit.value *= 2
    }

    fun retry() = retry.request()
}
```

- **The page calls `loadMore()` whenever the user is near the end.** Calling it many times is harmless: it does nothing until the longer list has arrived, or when there is no more.
- **What is on screen stays** while the longer list loads.

### Browse

| View model | Its page |
| --- | --- |
| `BrowseViewModel` | All movies, or all shows, with the genre and the order the user picked |
| `SeeAllViewModel` | All of what one row of Home shows the start of |

- **One `PaginatedItems` for each genre and order,** kept while the page is open. So going back to a genre shows it at once.
- **`SearchViewModel` finds movies and series by their name,** 300 ms (provisional) after the user stops typing. It has one `PaginatedItems` for the text, and shows it once that has an answer.
- **What the user picked is in `SavedStateHandle`,** so it is still there after Android killed the app. Leaving the page forgets it.
- **After Android killed the app, a list starts at 100 items again.** A place further down moves to the last of them. That is rare, and asking for thousands of items at launch would slow down every return.

## Home

`HomeLoader` puts Home together from the library, and `HomeViewModel` shows it as one state. The app only draws it.

```kotlin
/** What Home shows. It opens with [featured], and the [rows] are below it. None of them is empty */
data class Home(val featured: Featured?, val rows: List<HomeRow>)

/** What Home opens with. For an episode, [title] is its series and [playItem] is the episode. Otherwise they are the same */
data class Featured(val title: Item, val playItem: Item)
```

| Row | What is in it |
| --- | --- |
| Continue watching | What to go on with: movies that were started, and one episode of each series. What was watched last comes first |
| Recently added in Movies, and in TV Shows | The newest first |
| A genre, such as "Crime TV Shows" | The newest of that genre. At most 4 of these rows for movies and 4 for shows (provisional) |

- **Continue watching is Jellyfin's Resume and Next Up in one row.** `mergeContinueWatching` merges them. A series shows the episode that was watched last when it was not finished, and otherwise the next one. An episode left halfway long ago therefore does not hold a series back.
- **The user's history gives the order,** since Jellyfin does not say when the series of a next episode was watched. Home looks at the last 50 (provisional). What is older comes last.
- **Movies and shows take turns,** in the recent additions and in the genres. `selectGenres` picks the genres: first the most common in Continue watching, then the most common among the recent additions. So a user who has not watched anything has them too.
- **Featured is the first of Continue watching,** or the newest addition when there is nothing to continue.
- **Home waits until every row has an answer,** so a slow row does not push the others down when it arrives.
- **An empty row is left out.** Then the next one takes its place.
- **An episode knows too little about its series,** such as its genres. So Home asks for the series of everything in Continue watching, in one request. Each item of a row comes with what it is about: its series for an episode, and otherwise the item itself.
- **At most 20 items in a row** (provisional). A row of recent additions or a genre that has more says so, and its page, See all, shows [all of them](#browse).
- **Without the server, the rows that are stored show,** with the notice that it cannot be reached. This is also what a cold start shows. Only when nothing is stored is there a problem in place of the page.

## Details

`DetailsLoader` puts the page of one item together, and `DetailsViewModel` shows it as one state. What it holds depends on the kind of item:

| Page of | Besides its `Details` |
| --- | --- |
| A movie | What is like it |
| A series | The episode to go on with, the seasons with the episodes of one of them, and what is like it |
| An episode | The seasons of its series, with the episodes of one of them |

- **The seasons are the same part on both pages, and in the player:** `Library.seasonEpisodes`. It opens at the season of the episode that will play. The specials come last.
- **A series plays its [next episode](../core/server-data.md#asking-jellyfin),** or its first one when it is watched to the end.
- **What the user chooses before playing,** a version, audio or subtitles, is kept by the view model and goes along to the player. Only what they chose goes along: after a choice of audio alone, the core still takes [the default](../core/playback.md#tracks-for-a-whole-show) for the subtitles. The page can still show an older one, from a stored answer.
- **A track chosen here or in the player is also remembered for the whole show,** with `SavedTracks.choose`. When that fails, it is only logged, and the choice holds for what plays now.
- **The last choice counts, wherever it was made.** `SavedTracks.choices` tells the pages that are still open. The page behind the player takes over a choice for its own file. After a choice in another episode of its show, it has the new defaults again.
- **The page only waits for its top:** the picture and the logo. No section is a part of its [first screen](#the-first-screen), although the first one looks in at the bottom. The user can play without it, so it appears when it is there.
- **`sections()` says what is below the top, and in which order.** Both apps build their page from it.
- **Other parts come later.** Seasons and "More like this" are null until they arrive. `sections()` ends before a part that is missing, so nothing moves when it arrives. Without an answer, "More like this" is empty.
- **A part that fails leaves the others as they are.** Without the server the page shows everything about it that is stored, and after a season that failed another can be chosen.
- **Nothing goes away while something newer loads:** the old episodes stay until those of another season are here. This includes coming back to the page, where a row that goes away would take the remote with it.

## What both apps share

The screens differ, but the design is one, and so are the rules for what the user reads and for Back. So this is written once:

| Folder | Holds |
| --- | --- |
| `ui/format/` | What the user reads about an item and its tracks, such as "S5 · E9 · 31 min left". What only one page says is beside that page, such as `DetailsFormatter` in `features/details/`. The texts themselves are in `strings.xml` |
| `ui/theme/` | The design's colours, its font, and how long everything takes to move |
| `ui/components/` | The small parts that draw one thing: `Label`, `Icon`, `RemoteImage`, `TitleLogo`, `Avatar`, `ProgressBar`, `Spinner`, and the wave of light over a page that loads. The icons themselves, the logo and the app's icon are in `res/` |
| `playback/` | Besides [the player itself](#player): `VideoSurface`, which is the picture, and `TextSubtitles` over it |
| `features/player/` | `SeekPreviewImage`, `RemainingTime` beside the bar, and which chapter plays |
| `images/` | [Coil](#images) for both apps, and the requests for what a page [shows first](#the-first-screen) |
| `navigation/` | `Navigator`, `NavigationHost` and `NavigationEffect`. How to use them is in the [TV's UI guide](../android-tv/ui-guide.md#moving-between-screens) |
| `features/signin/SignInDestination.kt` | Where someone can be before they are signed in, and where Back leads from there |
| `features/Destination.kt` | The same for a signed-in user, and the pages of the bar. The mobile app adds those that only it has |

- **A text that both apps show is here,** so it is translated once. One that only a single app shows is in that app.
- **The parts of a line are put together with `joinParts`, and a list with `joinList`,** since any name or rating can be in Hebrew or Arabic. Without them, a number after it is drawn on its other side: "IL-2 · הותר לכל h 29 min". A text in `strings.xml` that has a number right after a name needs `isolated()` for the name.
- **No sizes.** An icon has the size of the TV's design, and the mobile app gives it another one. A phone, a tablet and a TV have their own, so each app has its own text styles, made with `inter()`, and passes the size of a picture.
- **Nothing about the remote or the finger.** Focus and presses belong to the app.
- **No option for one of the apps.** A component here is the same in both. When one app needs it to do something else, such as to round the corners of a picture while it loads, each app has its own version, without the option. So `Cropped`, `ServerIcon` and `IntroSkip` are there twice.
- **View models use none of this.** They hold data, and the screen turns it into text.

## Session

One view model holds the open account. Every signed-in page belongs to the same activity, and gets what it needs from here:

```kotlin
/** The open account. Its session closes when the signed-in screens are gone */
class SessionViewModel(client: ClientInterface, accounts: Accounts, savedState: SavedStateHandle) : ViewModel() {
    val accountId: String = checkNotNull(savedState[ACCOUNT]) { "no account to open" }

    private val core = client.openSession(accountId)

    val session = Session(core)
    val retry = Retry()

    /** For the bar at the top of every page */
    val currentUser = flow {
        val accountIds = accounts.saved().map { it.id }
        emitAll(session.account().map { CurrentUser(it, maxOf(0, accountIds.indexOf(it.id))) })
    }.asUiState(viewModelScope, retry.requests)

    override fun onCleared() = core.close()
}
```

- **The bar shows the account that this device remembers at once,** and then what the server says, such as a new name or picture.
- **The `Client` belongs to the `Application`,** so there is one for the whole process.
- **It survives rotation and the home button.** It closes when the user switches or signs out, because that closes the activity. Without `close()`, its connection stays open until the garbage collector frees the session.
- **It comes back after Android kills the app.** `SavedStateHandle` is a small note Android keeps for us. It holds only the account's id.

## Player

| Part | Its one job |
| --- | --- |
| `ExoPlayerBackend` | Plays what the core asks for |
| `StreamTrackSelector` | Finds the server's tracks in one stream, and selects them |
| `TextSubtitles` | Draws the texts of [plain subtitles](#plain-subtitles) |
| `SubtitlePositioner` | Finds where each of them goes |
| `AssSubtitles` | Draws [styled subtitles](#styled-subtitles) with libass |
| `CompressedSubtitleExtractor` | Opens MKV files with [compressed subtitles](#compressed-subtitles) |
| `BlockDecompressor` | Unpacks one piece of them after the other |
| `SubtitleFontLoader` | Gets the fonts for them that a converted stream does not have |
| `PlayerEventReporter` | Tells the core what the player does with one stream |
| `CapabilityProbe` | Says what can be played right now |
| `SeekPreviewLoader` | Finds the picture of the place the user seeks to |
| `PlaybackSnapshot` | Where the user left a film, kept while Android has the app closed |
| `PlaybackItemLoader` | Finds what to play: the item, its file, and the episode after it |
| `PlayerViewModel` | Plays that for as long as the page is visible, and knows what the page shows |
| `SeekPreviewState` | Knows where the user seeks to, and has the picture of that moment |
| `EpisodePickerState` | Has the seasons of the series that plays, and the episodes of the one the user looks at |

```kotlin
/** Plays what the core asks for */
class ExoPlayerBackend(
    private val player: ExoPlayer,
    private val httpClient: OkHttpClient,
    private val probe: CapabilityProbe,
) : PlayerBackend {
    private val mainHandler = Handler(player.applicationLooper)
    private var reporter: PlayerEventReporter? = null

    override fun capabilities() = probe.capabilities()

    override fun load(stream: PlaybackStream, start: PlaybackStart, events: PlayerEventSender) = onMain {
        reporter?.close()

        player.setMediaSource(createMediaSource(stream), start.position.toMillis())
        player.playWhenReady = !start.paused
        reporter = PlayerEventReporter(player, events)

        player.prepare()
    }

    // select and stop also go through onMain

    private fun createMediaSource(stream: PlaybackStream): MediaSource {
        val httpFactory = OkHttpDataSource.Factory(httpClient).setDefaultRequestProperties(stream.headers)
        return DefaultMediaSourceFactory(httpFactory).createMediaSource(MediaItem.fromUri(stream.url))
    }

    private fun onMain(action: () -> Unit) {
        mainHandler.post(action)
    }
}
```

- **ExoPlayer is used only on the main thread.** The core calls from its own threads, so each call is posted there and returns at once. `capabilities()` is the exception: it answers on the caller's thread.
- **Each stream gets its own `PlayerEventReporter`,** with the `PlayerEventSender` that came with it. Closing the old one first means it cannot report about the new stream.
- **`Paused` means someone paused,** so it follows `playWhenReady`. `isPlaying` also turns false while buffering.
- **The player page's view model creates the player and releases it,** so its memory is only used while something plays.
- **The UI plays, pauses and seeks** on ExoPlayer directly.
- **[Where the intro is](../core/playback.md#intros)** is asked once for each file of an episode, while it starts to play, and never for a movie. Without an answer the page has no button for it.
- **The page follows the item's details while it plays.** It opens with what is stored, which can be from before the server got another file, made the previews, or had a next episode. For a series, the server says which episode to play before anything opens.
- **The episodes before and after the one that plays** come from one request, while it starts to play. Without an answer the page has no buttons for them.
- **The seasons in the player load when the user opens the list,** and it starts at the episode that plays each time. So starting a film does not wait for more requests.
- **New default tracks during playback change nothing that plays.** They come after each choice of the user, and `SeekPreviewState` only starts again when the pictures are others.
- **The backend says which tracks play,** as a `StateFlow`. The menus show those, so a selection that failed never shows as selected.
- **ExoPlayer selects tracks once it has read them from the file,** which is after `load`. So `StreamTrackSelector` keeps what is wanted, and selects it each time the tracks change.
- **A playback lasts as long as the page is visible.** When the app is left, it stops, and the TV has its decoder back. Coming back starts again at the same position, with the same tracks, and still paused if it was. This also holds after Android closed the app in the background: `PlaybackSnapshot` is in `SavedStateHandle`, read from the player when Android asks for it.
- **At most 64 MB of video waits in memory** (provisional). ExoPlayer's own limit is about twice that, and this TV gives an app 256 MB.
- Decoding is MediaCodec hardware.

### Plain subtitles

Subtitles without a look of their own, such as SRT and WebVTT, look as [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says under "Subtitles": Figtree in white, with one soft black blur behind it, even on all sides, and no box.

- **Our own `TextSubtitles` draws them, not Media3.** Media3's shadow has a fixed size, and falls to one side. It also measures from the picture, and a wide film would get smaller letters than others. The design measures from the player.
- **Media3 still draws subtitles that are pictures,** such as those of a Blu-ray. It gets the texts as well, and draws them invisible.
- **They lie over what darkens the film behind the controls,** so they stay white. The menus and lists are above them.
- **Inter stands in for the alphabets Figtree lacks,** such as Cyrillic and Greek. What Inter lacks too, such as Hebrew, comes from the device. Only these subtitles use Figtree, and it is in the app like Inter.
- **What a file says inside a text stays,** such as italics and colours.
- **None is lower than the design's 7% of the height, or than the top of the controls while they show,** whatever its file says. WebVTT gives most lines a place at the very bottom, and Jellyfin adds one when it converts a file. Two texts that meet there stand one above the other. One that belongs somewhere else, such as at the top, stays there.
- **In a small window over other apps they have no least size.** The 22 of the design would cover half of the film there.
- **Android's own settings for subtitles do not change them.** The design has settings for this, which are [not built yet](https://linear.app/eitanha/issue/EPH-11).

### Styled subtitles

ASS and its older form, SSA, say how each line looks and where it is: fonts, outlines, karaoke, movement, drawings. Of these, Media3 would only keep the colours, bold, italics, the size and the position, so [libass](https://github.com/libass/libass) draws them, through [libass-android](https://github.com/peerless2012/libass-android).

- **They stay where their author put them,** also when the controls show. A line often covers a sign in the picture, and would no longer be on it if it moved. Plain subtitles do move above the controls. Both are hidden while the user seeks.
- **They are drawn over the video, not into it,** so the video still goes from the decoder straight to the screen, also in HDR. The layer has the size of the picture.
- **Other films do not pay for it.** libass is loaded when a file has such subtitles, and the layer with its thread is only there while they are selected.
- **A paused film is drawn on as well,** 10 times a second (provisional). libass-android only draws when the film's time changes, so a jump, or subtitles that are chosen while paused, would not show until the film goes on. On the TV that is common, since OK pauses and shows the controls.
- **After a jump, a line that began before it can be missing** until the next one. The player reads the file again from the nearest whole picture, and the line is in the part before that. A subtitle file of its own is always read as a whole.
- **The fonts attached to an MKV are read with the file.** For a [converted stream](../core/playback.md#choosing-a-stream), `SubtitleFontLoader` downloads them right before the subtitles, so only when those are selected. libass keeps the font it first drew a style with, so one that comes later would not be used.
- **A film waits for its fonts, but at most 5 seconds** (provisional). Then a font of the device takes the place of those that are missing.
- **libass keeps its list of the device's fonts in the app's cache folder.** Without `XDG_CACHE_HOME` it finds no folder to write in, and reads all of them again for each film.
- **At most 32 MB of drawn letters stay in memory** (provisional). The library's own limit is 128 MB.
- **Two private fields of Media3's `MatroskaExtractor` are read by their name,** by libass-android. `consumer-rules.pro` keeps R8 from renaming them. After an update of Media3 or libass-android, play a file with styled subtitles in a release build.

| Decision | Buys | Costs |
| --- | --- | --- |
| libass through libass-android, not Media3's own drawing | Every style shows as its author meant it, as in mpv, which the desktop player uses | About 3 MB more to download for the two processors; one more library to keep in step with Media3. FriBidi in it is LGPL, which the app has to name once it is published |
| Its version 0.6.0-rc01, not the stable 0.5.1 | The right colours, and without a crash when the layer appears | A version that is not final. Go on to 0.6.0 when it is out |

### Compressed subtitles

Many MKV files have subtitles that are compressed with zlib. mkvmerge does this to some kinds of them unless it is told not to. Media3 1.11 refuses the whole file then, also while the subtitles are off. So `CompressedSubtitleExtractor` unpacks them before Media3's own reader gets them.

- **It is for subtitles of every kind:** plain, styled and pictures. After it, they are read as if they had never been compressed.
- **Other files do not pay for it.** Only the blocks of compressed subtitles are unpacked, with Android's own `Inflater`, always in the same memory, and on the thread that ExoPlayer loads with.
- **All compressed tracks of a file are unpacked,** since the reader does not know which one is selected.
- **A block that is broken, or bigger than 1 MB once unpacked, is skipped** (provisional), and the film plays on.
- **It goes with the first Media3 that reads these files itself.** That is in Media3's main branch, and not in 1.12. `withAssMkvSupport` of libass-android then takes its place.

| Decision | Buys | Costs |
| --- | --- | --- |
| Unpacked in the app, not converted by the server | The film plays directly, in its original quality, and the server has nothing to do | Code that follows how Media3's MKV reader works inside, so it has to be tried again after each update of Media3 |

### Pictures while seeking

The page tells the view model's `seekPreview`, a `SeekPreviewState`, where the mark is with `updatePosition(position)`, and shows its `preview`. `SeekPreviewLoader` finds it on the [sheets the server has](../core/images.md#previews):

| `preview` | Means |
| --- | --- |
| Null | The user does not seek, or there is no picture |
| A `SeekPreview` without a picture | The first one still loads |
| A `SeekPreview` with a picture | The picture of that place |

- **All sheets are stored on the device before the user seeks.** While a key is held, the mark needs another one about every second, which is faster than some servers send them. So they are downloaded as soon as the film plays, the closest ones first. For two hours that is about 4 MB.
- **Only the one picture is decoded, never the whole sheet.** Measured on the TV with 10 × 10 pictures, 320 pixels wide:

  | | Time | In memory |
  | --- | --- | --- |
  | One picture | 4 to 29 ms, more at the bottom of the sheet | 0.2 MB |
  | The whole sheet | 155 ms | 22 MB |

- **They keep all their colours,** with four bytes for a pixel. With two, dark scenes turned into blocks, as if they were compressed too much.
- **The last picture stays until the next is there,** and when the mark is faster than the pictures, some are left out.
- **It takes the sharpest ones that are not wider than they are drawn.**
- **Coil downloads the sheets,** so it also stores them, like [other pictures](#images).

### Capabilities

**MPEG-TS is left out,** although ExoPlayer plays most of it. Blu-rays and camcorders write packets of 192 bytes (`.m2ts`), which it cannot open, and Jellyfin has one name for both. So the server puts all of it in another container, which costs it little, since it does not encode anything again.

| Part of the answer | Read |
| --- | --- |
| What the device can decode | Once, as it never changes |
| What the connected screen and sound system accept | Before each playback, as the user can plug in or turn on another one |

The second part matters because sound the device cannot decode still plays directly if a connected receiver can decode it.

## Network

- ExoPlayer and Coil share one OkHttp client.
- **Self-signed certificates:** for each new connection, OkHttp accepts what Android trusts, or a certificate for which the core's [`trusts(address, fingerprint)`](../core/servers.md#certificates-and-plain-http) is true. A certificate the user accepts therefore works at once. Two classes ask the core: the trust manager, and the hostname verifier, since a home server's certificate often has another name in it.
- **The core asks Android which certificates it trusts.** This needs two things in this layer: `Certificates.useAndroid(context)`, called at launch before the first connection, and rustls's small Kotlin library, whose version must be the one in `Cargo.lock`. The call goes through JNI, since UniFFI cannot pass a `Context`.
- **Cleartext traffic is enabled,** so ExoPlayer and Coil can reach plain-HTTP home servers. This takes a network security config of our own, `network.xml`. rustls's Kotlin library brings one that forbids plain HTTP, and with any such config Android ignores `usesCleartextTraffic`. The core's own networking does not use this setting.
- The layer calls the core's [`reconnect()`](../core/structure.md#client-and-session) when the network changes and when the app becomes visible again.
- An app that targets Android 17 or newer must ask the user for permission to reach the local network (`ACCESS_LOCAL_NETWORK`). Server discovery and home addresses need it.

## Images

Coil does the caching, downloading and decoding. It is set up once, when the app starts, with `client.images()`, and serves every page, also before sign-in. Three small parts connect it to the core:

- **`SizedImage`,** an `Image`, the width it is drawn at, and whether its download is repeated. Its key is made of the first two, and Coil's memory and disk caches both use the key, never the [URL](../core/images.md).
- **`PreviewSheetImage`,** a sheet of [previews](#pictures-while-seeking), with a key of its own. It asks the session where the sheet is.
- **`ResolvingNetworkClient`,** a decorator around Coil's own downloader. Coil calls it only for a picture that is in neither cache:

```kotlin
/** Downloads a picture from the address the server has at that moment */
class ResolvingNetworkClient(
    private val http: NetworkClient,
    private val where: suspend () -> Download, // Its URL, and the headers to send
) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        val download = where()
        val headers = request.headers.newBuilder().addAll(download.headers).build()
        return http.executeRequest(request.copy(url = download.url, headers = headers), block)
    }
}
```

- **A download that fails for a moment is repeated,** after half a second and once more after 2 seconds. Otherwise a card would stay grey until its page is opened again. `RetryingNetworkClient`, a decorator around `ResolvingNetworkClient`, does this when the connection fails or the server has a problem (500 or higher), and each try goes to the address the core has at that moment. The core does not repeat a request that was cut off ([errors](../core/errors.md#retries)), but asking for a picture changes nothing on the server. A 404 is not repeated: it is the server's answer that there is no such picture. A logo is not repeated either: its title takes its place at once, and would otherwise be missing during the pauses. The `Image` does not say that it is a logo, so what asks for it does: `TitleLogo`, which draws one, and `Context.logo`, which loads one ahead.
- **Only pictures are stored.** Coil would also store a 404, and never ask again, so a picture that was missing for a minute would be missing for good. `OnlyPictures` leaves those out.
- **Saved pictures show at once,** also offline or before the server's address is known.
- Coil decodes a picture at the size it is drawn, in both apps. Its memory cache holds 48 MB, and does not grow with the library.
- **It does not ask Android whether there is internet,** since a home server also answers without it.
- **A picture that the server does not have is not asked for again for a minute.** Otherwise a page would wait for a missing logo twice, once for its first screen and once itself, before the title takes its place.
- **What is in memory is found on the main thread,** and so it is there in the first frame that asks for it. [`FirstPictures`](#the-first-screen) depends on this. Only a request with the same size, crop and scale finds it again, so what is loaded ahead is asked for by the same function as what is drawn.
- **It loads and decodes on two threads with a low priority,** so loading pictures does not make the TV stutter. [What was measured](../android-tv/performance.md#loading-pictures-took-the-processor).
- Provisional limit, to adjust after measuring on the TV: at most two full-screen backdrops in memory.

## Logging

| Source | Bridge into [the core's log](../core/logging.md) |
| --- | --- |
| Kotlin | A small `Log` object calls an exported `log(level, target, message)`; checks the level before crossing into Rust |
| ExoPlayer | Media3's replaceable logger, sent to the Kotlin `Log` object |
| Kotlin crashes | An uncaught exception handler logs the exception, then lets the app crash as usual |

## Storage

- **Access tokens:** `EncryptedTokenStore`, one small encrypted file. The key that opens it is in the Android Keystore, which stores keys, not data. If the file can never be opened again, because it is broken or its key is lost, it counts as empty, a new key is made, and the users sign in again. Any other problem of the Keystore can pass, so then the call fails and nothing is written. Otherwise one bad moment would sign out everyone on the TV.
- **Not in Android's backups:** the token file and the core's databases are in `noBackupFilesDir`. The Keystore's key is never backed up, so a restored token could not be read.
- **[Device id](../core/servers.md#device-id):** `ANDROID_ID`, which survives reinstalling the app. Builds signed with the same key share it, so a test build that runs next to the released app is signed with another key.
- **App settings:** `SettingsStore`, on DataStore. They are the device's, and hold for everyone who uses the app on it. `SettingsViewModel` is for the page that shows and changes them. So far that is how far a skip goes, and whether the next episode starts by itself. Only the mobile app reads them, since the TV app has no Settings yet.
