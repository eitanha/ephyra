# Android TV UI guide

**Read when:** writing or changing a TV screen or component.
**Covers:** how UI code is written with Jetpack Compose: control flow, folders, screens, navigation, components, lists, focus, sounds, styling and drawing cost.
**Code in general:** [code guide](../code-guide.md). **What it looks like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p). **Why rows are built as they are:** [making the TV app smooth](performance.md). **Component overview:** [structure.md](structure.md).

## Keep the control flow simple

**This is the most important rule of this guide.** Anyone should be able to open a screen, read it once from top to bottom, and know what it shows and when.

- **One direction.** The state goes down into the components, and presses come back up through functions such as `onOpen(item)`. Nothing else connects them.
- **One state per screen,** from its view model. The screen shows it and decides nothing itself.
- **One place decides what is on the page,** in one `when` at its top. Components below it do not check again whether something is loading or missing.
- **One job per composable.** If it needs a comment to explain its branches, split it.
- **At most two levels of nesting** of conditions and loops, as in all [our code](../code-guide.md#control-flow).
- **No effects in screens.** `LaunchedEffect` and `snapshotFlow` run at another moment than the code around them, which makes them hard to follow. They live in the few helpers of this guide, each with one job.
- **No second copy of a state.** What can be worked out from the state is worked out where it is shown.
- **What a component needs is a parameter,** never a `CompositionLocal` of our own.

```kotlin
// Bad: three states that can contradict each other, and an effect that ties them together
var loading by remember { mutableStateOf(true) }
var failed by remember { mutableStateOf(false) }
var movie by remember { mutableStateOf<Details?>(null) }

LaunchedEffect(id) {
    try { movie = library.load(id) } catch (e: Exception) { failed = true }
    loading = false
}
if (loading && !failed) Shapes() else if (movie != null) { if (failed) Notice(); Content(movie!!) }

// Good: one state, and one place that decides
Page(state, loading = { DetailsShapes() }) { details ->
    DetailsContent(details, play)
}
```

Lists of cards cannot be this simple, because they have to be [fast](#always-make-it-fast). The complexity stays inside: from outside each takes its cards and what OK does, like any other list.

## Always make it fast

**Every page gets these optimizations from the start, not after it stutters.** A TV has a weak processor. An emulator and a fast phone hide all of this, so code that skips a rule looks fine until it runs on a TV. Leaving one out needs a reason, in a comment.

| Rule | Instead of | What it cost on the TV |
| --- | --- | --- |
| **A list of cards is one element that draws its cards:** [`CardRow`](#lists), [`PosterGrid`](#grids), or Home's rows | `LazyRow`, `LazyColumn` or an element for each card | Compose needed more than a frame to build a row |
| **Layers take turns showing the cards or lines,** so moving builds nothing | Making a card when it comes on the screen | The same |
| **Each card is a layer of its own,** and is only drawn again when something on it changes | Drawing the whole list when one picture arrives | 10 ms of each frame |
| **The loop that moves a list sets plain values,** on each layer | A `derivedStateOf` in each card that depends on the scroll position | A third of the main thread's time |
| **What belongs together is one state,** such as all texts of a card | A state for each text | Each card drawn three times |
| **[`Motion`](performance.md#each-key-press-stopped-the-movement) moves everything the remote moves,** also from section to section | `animateTo`, `animateScrollToItem` or an animation for each key | The list stood still at each repeat of a held key |
| **Pictures and texts are made on [`IMAGE_DISPATCHER`](performance.md#loading-pictures-took-the-processor),** for what is near the screen only | Loading or measuring while drawing or composing | Late frames while pictures load |
| **Pictures are cut, rounded and shaded once,** when they load | `clip`, a gradient or a shape over a picture | A layer in every frame |
| **What moves is read only while drawing,** in `graphicsLayer { }` or `drawBehind` | Reading it while composing | The page built again in every frame |
| **A page with much on it is built over several frames** when it opens | Everything in the first frame | A freeze when it opens |
| **The [Baseline Profile](performance.md#the-profile-must-cover-every-page) covers the page.** Add it to `profile.sh`, and record again | An old profile | The page runs uncompiled at first |

A text shortened with "…" also needs a layer that is big enough for it: Android leaves out one that is outside its layer.

**Use what exists.** A new kind of card is a new `CardLook`, not a new list. Only a list that moves in a way none of these do is built anew, by the same rules.

Buttons, chips, menus and forms are ordinary elements. There are few, and they stand still.

**When a page is finished,** `smooth.py` gets a test for it, and it runs once on a TV. The goal is no frame that is later than one frame. [How](performance.md#measuring-smoothness).

## Folders

```text
app-tv/
├─ SignInActivity, SignInScreens    create the screens before sign-in, and move between them
├─ MainActivity, Screens            the same for a signed-in user
├─ signin/
├─ home/                     one folder per screen: the screen and what only it uses
├─ details/
├─ player/
├─ browse/                   Movies, TV Shows and See all, with their grid
├─ components/               what more than one screen uses: CardRow, GlassButton
└─ ui/                       the helpers in this guide, the loop that moves lists, and text styles
```

A component starts in the folder of its screen, and moves to `components/` when a second screen needs it. What the mobile app needs in the same way is in the [shared layer](../android-shared/structure.md#what-both-apps-share).

## Screens

A screen is a function that connects a view model to a page:

```kotlin
@Composable
fun DetailsScreen(viewModel: DetailsViewModel, play: (Item) -> Unit, signIn: () -> Unit) {
    val state by viewModel.details.collectAsStateWithLifecycle()

    Page(state, viewModel::retry, signIn, loading = { DetailsShapes() }) { details ->
        DetailsContent(details, play)
    }
}
```

- **Its needs are its parameters:** the view model, and a function for each thing the user can do that leaves the page. No screen looks anything up.
- **`collectAsStateWithLifecycle`,** not `collectAsState`, so nothing loads for a page that is hidden.
- **`DetailsContent` takes plain values,** so a preview or a test can show it without a view model.

### What a page shows

Every page handles all of these. They follow from its [`UiState`](../android-shared/structure.md#core-library):

| Value | Error | The page shows |
| --- | --- | --- |
| Yes | None | The content. An empty list says so, and offers a way out |
| Yes | Yes | The content, with a message and "Try again" |
| None | Yes | Only the message and "Try again" |
| None | None | The loading screen: grey shapes where the content will be |

`Page` does this once, for all of them:

```kotlin
/** What every page shows: its content, a problem, or its loading screen */
@Composable
fun <T : Any> Page(
    state: UiState<T>,
    retry: () -> Unit,
    signIn: () -> Unit = retry,
    notice: PaddingValues? = UnderBar,
    loading: @Composable () -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val (value, error) = state
    val page = remember { FocusRequester() }

    when {
        value != null -> Box(Modifier.focusRequester(page).focusGroup()) { content(value) }
        error != null -> Problem(error, retry, signIn)
        else -> loading()
    }

    if (value != null && error != null && notice != null) Notice(error, page, retry, signIn, Modifier.padding(notice))
}
```

- **A page has no value until [its first screen has loaded](../android-shared/structure.md#the-first-screen).** So it goes once from the loading screen to the content, and never back. The page itself does nothing for this.
- **The content is only built when it shows,** so while a page loads there is nothing the remote could press.
- **A wave of light goes over the grey shapes,** those at the left first. It starts from the shapes at rest, which are almost as dark as the page, so a page that is ready early does not flash. Only the drawing reads where the wave is. When animations are turned off in Android, the shapes stay at rest.
- **The remote has to be able to reach the notice, and to leave it.** `Notice` leads Down to the page it is on, and gives the remote back to it when the button is pressed. A page whose own header is in that corner passes `notice = null` and shows the `Notice` itself. On the pages of posters it takes the place of the order.
- **`Unauthorized` offers "Sign in" instead of "Try again",** since nothing else helps. Pages before sign-in leave `signIn` out.

### A page that leaves by itself

Adding a server ends when the server answers, not when a button is pressed. The view model's state says so, and `NavigationEffect` leaves:

```kotlin
NavigationEffect((state as? AddServerState.Added)?.server, added)
```

The page has to be closed when it leaves. Otherwise it still has its result when the user comes back, and leaves again.

## Moving between screens

Screens do not know each other. A screen calls a function it was given, and `Screens` decides what opens. The library is Navigation 3, where the open screens are a list, and Back closes the last.

```kotlin
@Serializable
interface Destination : NavKey {
    @Serializable data object Home : Destination
    @Serializable data class Details(val itemId: String) : Destination
    @Serializable data class Player(val itemId: String) : Destination
}
```

```kotlin
/** Creates every screen with what it needs, and moves between them */
@Composable
fun Screens(library: Library) {
    val navigator = rememberNavigator(Destination.Home)

    NavigationHost(navigator, NoMovement) {
        entry<Destination.Home> { page ->
            HomeScreen(
                viewModel = viewModel { HomeViewModel(library) },
                open = { item -> navigator.openDetails(page, item.id) },
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel = viewModel { DetailsViewModel(library, page.itemId) },
                play = { request -> navigator.openPlayer(page, request) },
            )
        }
        // ...
    }
}
```

`Navigator` has the back stack, and is the only one that changes it. Every change says which page it comes from:

```kotlin
navigator.navigate(page, to)          // Back leads to this page again
navigator.navigateFromRoot(page, to)  // Back leads to the first page
navigator.replace(page, to)           // Back leads to where it would have from this page
navigator.popTo(page, to)             // Goes back to one that is open already, and closes what is after it
navigator.goBack(page)
```

- **Never change the back stack itself.** It is not reachable from a screen, so that these rules hold for every page, also a new one:
  - **A page that is opened starts from its beginning,** also when it was open before. Only Back returns to where the user was.
  - **Only the page that the user sees changes something.** A quick second press still reaches the page that was just left, and would open a second one.
  - **Opening the page that the user sees does nothing.** Otherwise Back would lead to the same page again.
- **What a page remembers belongs to a `BackStackEntry`,** and not to its `Destination`. Every opening is a new entry with its own id, so nothing passes from one to the next: neither the place, nor the view model, nor the focus.
- **What a move means is in the shared `Destination.kt`,** and before sign-in in `SignInDestination.kt`, such as a series and its episodes being one page for Back. A screen only says what the user chose.
- **Every new rule about Back gets a test,** in `DestinationTest` or `SignInDestinationTest`. It needs no device.

Both activities show their pages with `NavigationHost`, so it is set up once:

```kotlin
/** Shows the page the [navigator] is at. Each entry has its own state and view model, and keeps them until it is closed */
@Composable
fun NavigationHost(navigator: Navigator, transition: ContentTransform, pages: EntryProviderScope<NavKey>.() -> Unit) {
    val pageOf = entryProvider(builder = pages)

    NavDisplay(
        backStack = navigator.entries,
        onBack = { navigator.goBack(navigator.current) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { transition },
        popTransitionSpec = { transition },
        predictivePopTransitionSpec = { transition },
        entryProvider = { entry ->
            val page = pageOf(entry.destination)
            NavEntry(entry, contentKey = entry.id) { page.Content() }
        },
    )
}
```

- **Pass both decorators, in this order.** The first keeps each page's scroll position and place while another page covers it. The second gives each open page its own view model, and clears it when the page closes.
- **Pass an id to a screen, never the item.** The back stack is saved, so it returns after Android has killed the app. The screen loads the item, so it is always current.
- **No animation between screens.** It would draw two full pages in every frame.

## Components

A component is a function. Its name is the usual term for what it is, by the [naming rules](../code-guide.md#naming), and the one of the design when that is such a term.

```kotlin
@Composable
fun Chip(text: String, press: () -> Unit, on: Boolean, height: Dp, modifier: Modifier = Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Box(
        modifier
            .height(height)
            .drawBehind { chip(on, focused) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(horizontal = 12.dp),
        Alignment.Center,
    ) {
        Label(text, TextStyles.SmallButton, chipText(on, focused), lines = 1)
    }
}
```

- **A card is not a component of its own.** It is drawn by [its list](#always-make-it-fast).
- **Compose's basic parts only** (`foundation`), no Material. The design has its own look, and Material would add its own shapes, colours and focus effects to remove again.
- **`modifier` is the last parameter, with a default,** and goes on the outermost element. A component knows how it looks; whoever uses it decides where it goes and how it gets the focus.
- **Plain values in, functions out.** Data classes with `val`s let Compose skip a component whose values did not change.

## Lists

Every list of cards draws its cards itself, for the [reasons above](#always-make-it-fast).

| List | Built as |
| --- | --- |
| Movies, TV Shows, See all | [`PosterGrid`](#grids) |
| Rows on Home | [Elements of their own](#rows-on-home), since their cards widen |
| Every other row, such as episodes and cast | [`CardRow`](#rows-of-cards) |
| Seasons | `ChipRow`: a `LazyRow`, since a few chips are not cards |

### Rows of cards

```kotlin
CardRow(episodes.map(cards::episode), DetailsLooks.Episode, remote, press = { open(episodes[it].id) }, modifier = row(1))
```

| Part | Its one job |
| --- | --- |
| `CardContent` | What a card shows: its picture and texts, and marks such as "watched" |
| `CardLook` | How big the cards of a list are, and their text styles. The same for all of them |
| `CardStudio` | Makes the pictures and texts, in the background |
| `drawCard` | Draws one card. The grid uses it too |
| `CardRowMotion` | Moves the remote and the row |
| `CardRowState` | Connects them, has only the cards near the screen ready, and [keeps the remote's place](#focus) |

- **The selected card stays at the left** and the row slides under it. At its end the row stops, and the remote goes on.
- **`remote` is the page's own `Remote`,** which knows whether a key is held.
- **It describes the selected card** to screen readers, since the cards are not elements.

### Grids

Every page of posters is a `PosterGrid`:

```kotlin
val grid = rememberGrid(texts)

PosterGrid(grid, movies, Sort.NAME, more = list::more, open = open, modifier = Modifier.startFocus(inBar))
```

[How it is built, and why](performance.md#the-grid-of-posters).

| Part | Its one job |
| --- | --- |
| `gridLines` | Puts items in lines of 7. A heading starts a new one |
| `GridPlan` | Knows where each line is, and how far the grid moves up for it |
| `GridMotion` | Moves the remote and the grid |
| `GridParts` | Has pictures and texts ready for the lines near the screen, and drops the others |
| `PosterLine` | One line. Each of its posters is a layer of its own, drawn by `drawCard` |
| `GridState` | Connects them, and [keeps the remote's place](#focus) |

- **`leave` gets the arrow key that has no poster to go to,** and says whether the remote left. Up leads to the header, and Right to a notice when there is one.
- **It asks for [`more`](../android-shared/structure.md#big-lists)** when the remote is past the middle of what is loaded.
- **It describes the selected poster** to screen readers, since the posters are not elements.
- **`grid.scrolled` moves what is above it,** such as the header. Read it only while drawing.

### Rows on Home

Home's cards widen, and one row takes the place of another while a key is held. The rows are one element that draws their cards. "Continue watching" is a second one, built the same way. [How it is built, and why](performance.md#an-element-per-card-was-too-slow).

- **It describes the selected card** and its row to screen readers, since the cards are not elements.
- **What the design asks:** below the top of Home, two rows show. The current one is enlarged, and has details below its selected card. The next one is smaller. The sizes are in the design.
- **A new way of moving needs a new [rehearsal](performance.md#the-first-scrolls-froze).** Otherwise it freezes the first time, on a TV that has not used the app before.
- **Everything moves with one [loop](performance.md#each-key-press-stopped-the-movement).** It jumps to the end when animations are turned off in Android's settings, since only Compose's own animations do that by themselves.

## Focus

The remote moves the focus, and Compose finds the next element by its position. Two things need code of ours:

| What happens | Without our code | With `Place` |
| --- | --- | --- |
| Open a movie, then go back | The first movie on screen | Same movie, also after Android killed the app |
| The focused movie leaves the list | Jumps to another row, or off the list | The one that took its place, or next to it |

Going up to the buttons and down again returns to the same movie with Compose's own `focusRestorer`.

**Buttons and other things that are always there use `Parts`,** which remembers which one the remote was in last, also after going back or after Android killed the app:

```kotlin
val buttons = rememberParts()

with(buttons) {
    Row(Modifier.parts()) {
        PrimaryButton(resume, play, Modifier.part(0))
        GlassButton(moreInfo, open, modifier = Modifier.part(1))
    }
}
```

`focusRestorer` does not work there: it has a memory of its own, and went back to an older button when the focused one had disappeared, such as "Try again".

`Place` remembers where the remote is:

```kotlin
/** Where the remote is in a list. Not a state, so moving the remote rebuilds nothing */
class Place(key: String = "", index: Int = 0) {
    var key = key
        private set
    var index = index
        private set

    fun set(key: String, index: Int) {
        this.key = key
        this.index = index
    }

    /** Where to go on in a new list: at the same item, or at the one that took its place */
    fun startIn(keys: List<String>): Int {
        val same = keys.indexOf(key)
        return if (same >= 0) same else index.coerceIn(0, maxOf(0, keys.lastIndex))
    }

    companion object {
        val Saver = listSaver<Place, Any>(
            save = { listOf(it.key, it.index) },
            restore = { (key, index) -> Place(key as String, index as Int) },
        )
    }
}
```

- **`Places` holds a `Place` for each list of a page,** by the list's name. Home has one for its rows and one for the cards of each row.
- **A page asks for the focus once,** when its content first arrives, with `Modifier.startFocus()`. A Details page puts it on Play or Resume.
- **One frame later, not at once.** Before that the cards do not exist, and the focus goes to the first button on the page.
- **Do not ask for the focus where it already is.** For a group that holds it, `requestFocus()` skips `onEnter` and moves the focus to the nearest thing inside. `startFocus` checks this, since Android may have brought the remote there before.
- **A page with the bar is a `BarPage`.** It leads the remote between the bar and the page, and says where the remote enters. See [below](#the-remote-is-always-somewhere).
- **What is saved needs a key that stays the same.** `key(…)` around something with `rememberSaveable` takes texts and numbers. A class with an enum in it has another hash each time the app starts, so what it saved is not found again.
- **Never take the focus from somewhere else.** A list that changes only moves its own place, so a user who is on a button stays there.

### The remote is always somewhere

When what has the remote goes away, such as a page the user leaves, Android gives it to the first thing on the screen that can have it, in the same frame. A new page is not laid out by then, or still loads, so that was the bar: its tab lit up for a moment, each time a page opened.

- **Every page says where the remote enters,** with `onEnter`. `BarPage` leads it to the content, and never to the bar when a page opens or Back returns to it. `Parts` leads to the button used last.
- **The bar is entered at the tab of the page,** with `Modifier.entersAt`. It remembers nothing.
- **A page without the bar needs nothing for this.** While it loads, there is nothing on it that could have the remote.
- **`BarPage` has a place where the remote waits,** which nobody sees. It gets the remote when the content cannot have it yet. The content takes it from there with `startFocus`.
- **Never correct it afterwards.** Moving the focus from a wrong place to the right one is what the user sees as a flash.

### What opens over a page

Menus, and the lists in the player, are a `FadingPopup`: a window of its own, which has the remote until Back closes it. After that the remote is on the button that opened it, without any code for it.

- **It is always on the page, with `open`,** and not inside an `if`. Otherwise it would be gone before it can fade out.
- **Keys that play and pause go on to the page,** since a window of its own would keep them from the player. `FadingPopup` does this for all of them.
- **It lets go of the remote as soon as it closes,** not when it has faded. So a key pressed meanwhile reaches the page.

### Text fields

**OK opens the keyboard, not the focus,** so the remote can pass over a field. Compose does not do this by itself. With `showKeyboardOnFocus = false`, OK does nothing at all, and some remotes send Enter for OK, which would send the empty field. So the field turns it on when OK is pressed, and off when the focus leaves:

```kotlin
var typing by remember { mutableStateOf(false) }

BasicTextField(
    text,
    modifier
        .onFocusChanged { if (!it.isFocused) typing = false }
        .onOk(unless = { keyboardIsOpen }) {
            typing = true
            onScreen?.show()
        },
    keyboardOptions = keyboard.copy(showKeyboardOnFocus = typing),
)
```

- **Ask `isOk` whether a key is OK,** in `ui/Keys.kt`, and never compare with one key. `onOk` acts when the key is let go, as a button does, because otherwise the keyboard gets the rest of the press.
- **The keyboard covers the lower half of the screen,** and tells Android that it has no height, so Android moves nothing. A form that reaches that far uses `aboveKeyboard()`, which moves it up while the keyboard is open. Its activity has to call `enableEdgeToEdge()`, or Android 14 and older do not tell the page about the keyboard.
- **A password uses `BasicSecureTextField`,** and `remember`, not `rememberTextFieldState`, which would give Android a copy to save.
- **The keyboard's own Enter closes it,** then does what the page's main button does.
- **Test with the remote's keys.** `adb shell input text` types without the keyboard, so it works even when the keyboard never opens.

### The focused look

It belongs to the component, so it is the same on every screen.

- **A card gets a white ring and grows a little.** `drawCard` draws both, and moves the texts out of the ring's way. How much of it shows, from 0 to 1, comes from `Looks`, which each list's motion has. While a key is held the ring goes over at once.
- **Everything that moves takes `MOVE_DURATION` with `MOVE_EASING`,** both in the shared `ui/theme/Motion.kt`, so a ring, a row and a page move as one. What comes and goes in its place, such as the controls of the player, takes `fadeSpec()`.
- **Buttons change their colours instead,** and read `remote.collectIsFocusedAsState()`. One that can be on, such as Watched or a season, still shows that with the remote on it.
- **How much each component grows** is in the design, under "Interaction states: TV".

### No navigation sounds

The app is silent when the user moves or presses OK. This is a choice: it is nicer to use without sounds. One setting in the app's theme does this for every screen:

```xml
<item name="android:soundEffectsEnabled">false</item>
```

The sounds were also uneven. Android plays one only when the focus goes to another element, and the [rows on Home](#rows-on-home) are one element, so moving inside them was silent anyway. If the sounds ever come back, the rows have to call `View.playSoundEffect` themselves when the selection moves.

## Styling

- **Halve the design's sizes.** It is drawn at 1920 × 1080, and Android TV counts that screen as 960 × 540. So 40 becomes `20.dp`, and text of 22 becomes `11.sp`.
- **Colours and text styles are named by their role** in the design: `Colors.Accent`, `TextStyles.RowTitle`. Not by how they look: `Grey2`, `Bold14`.
- **A component holds no colour and no text size of its own.** It uses a name from `Colors` or `TextStyles`.
- **One dark theme,** so these are plain objects.
- **What the user reads is in `strings.xml`,** [the shared one](../android-shared/structure.md#what-both-apps-share) when the mobile app says it too, also when it is built from parts, such as "31 min left".
- **The font, Inter, is in the app.** It is not downloaded. `inter()` makes a text style with it.

## Drawing cost

More rules for anything that is drawn, besides those for [every page](#always-make-it-fast). Where they come from is in [making the TV app smooth](performance.md).

- **One full-screen layer.** A backdrop's gradients are drawn into the picture once, when it loads.
- **Fade with `CompositingStrategy.ModulateAlpha`,** where nothing in the element overlaps. `Modifier.leaves` does this for what fades when the user moves down a page.
- **No blur.** The design's glass surfaces blur what is behind them. Use the glass colour without the blur.
- **Ask for a picture at the size it is drawn.**
- **`Cropped` cuts and shades a picture** when it loads. Another change is a Coil `Transformation` of its own.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Navigation 3 | The open screens are a plain list, saved for us; each page keeps its state and its view model | A young library, without anything for TV |
| Compose's basic parts, no Material | No look to undo, and less code in the app | We write our own buttons and text component |
| One grid for every page of posters | The code for moving and focus is written and tested once | A page with another kind of card needs its own |
| All lists of cards draw their cards | Smooth while a key is held, on every page | [Code of our own](performance.md#downsides) for what Compose does for elements |
