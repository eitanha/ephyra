# Android TV UI guide

**Read when:** writing or changing a TV screen or component.
**Covers:** how UI code is written with Jetpack Compose: control flow, folders, screens, navigation, components, lists, focus, sounds, styling and drawing cost.
**Code in general:** [code guide](../code-guide.md). **What it looks like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p). **Why rows are built as they are:** [making the TV app smooth](performance.md). **Component overview:** [structure.md](structure.md).

## Keep the control flow simple

**This is the most important rule of this guide.** Anyone should be able to open a screen, read it once from top to bottom, and know what it shows and when.

- **One direction.** The state goes down into the components, and presses come back up through functions such as `open(item)`. Nothing else connects them.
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

The [rows on Home](#rows-on-home) are the one component that cannot be this simple, because they have to be fast. The complexity stays inside: from outside it takes rows of items and `open(item)`, like any other list.

## Folders

```text
app-tv/
├─ SignInActivity, SignInScreens    create the screens before sign-in, and move between them
├─ MainActivity, Screens            the same for a signed-in user
├─ signin/
├─ home/                     one folder per screen: the screen and what only it uses
├─ details/
├─ player/
├─ later/                    what a page shows that is not built yet
├─ components/               what more than one screen uses: PosterCard, GlassButton, GenreChip
└─ ui/                       the helpers in this guide, colours and text styles
```

A component starts in the folder of its screen, and moves to `components/` when a second screen needs it.

## Screens

A screen is a function that connects a view model to a page:

```kotlin
@Composable
fun DetailsScreen(viewModel: DetailsViewModel, play: (Item) -> Unit, signIn: () -> Unit) {
    val state by viewModel.details.collectAsStateWithLifecycle()

    Page(state, viewModel::tryAgain, signIn, loading = { DetailsShapes() }) { details ->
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
| None | None | Grey shapes where the content will be |

`Page` does this once, for all of them:

```kotlin
/** What every page shows: its content, a problem, or grey shapes while it loads */
@Composable
fun <T : Any> Page(
    state: UiState<T>,
    tryAgain: () -> Unit,
    signIn: () -> Unit = tryAgain,
    loading: @Composable () -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val (value, error) = state

    when {
        value != null -> content(value)
        error != null -> Problem(error, tryAgain, signIn)
        else -> loading()
    }

    if (value != null && error != null) Notice(error, tryAgain, signIn)
}
```

- **`Unauthorized` offers "Sign in" instead of "Try again",** since nothing else helps. Pages before sign-in leave `signIn` out.

### A page that leaves by itself

Adding a server ends when the server answers, not when a button is pressed. The view model's state says so, and `WhenDone` leaves:

```kotlin
WhenDone((state as? AddServerState.Added)?.server, added)
```

The page has to be closed when it leaves. Otherwise it still has its result when the user comes back, and leaves again.

## Moving between screens

Screens do not know each other. A screen calls a function it was given, and `Screens` decides what opens. The library is Navigation 3, where the open screens are a list: adding to it opens a screen, and Back removes the last.

```kotlin
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination
    @Serializable data class Details(val item: String) : Destination
    @Serializable data class Player(val item: String) : Destination
}
```

```kotlin
/** Creates every screen with what it needs, and moves between them */
@Composable
fun Screens(library: Library) {
    val open = rememberNavBackStack(Destination.Home)

    Pages(open) {
        entry<Destination.Home> {
            HomeScreen(
                viewModel = viewModel { HomeViewModel(library) },
                open = { item -> open.add(Destination.Details(item.id)) },
            )
        }
        entry<Destination.Details> { details ->
            DetailsScreen(
                viewModel = viewModel { DetailsViewModel(library, details.item) },
                play = { item -> open.add(Destination.Player(item.id)) },
            )
        }
        // ...
    }
}
```

Both activities show their list with `Pages`, so it is set up once:

```kotlin
/** Shows the last of the open screens. Each keeps its state and its view model until it is closed */
@Composable
fun Pages(open: NavBackStack<NavKey>, screens: EntryProviderScope<NavKey>.() -> Unit) {
    val still = EnterTransition.None togetherWith ExitTransition.None

    NavDisplay(
        backStack = open,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { still },
        popTransitionSpec = { still },
        predictivePopTransitionSpec = { still },
        entryProvider = entryProvider(builder = screens),
    )
}
```

- **Pass both decorators, in this order.** The first keeps each page's scroll position and place while another page covers it. The second gives each open page its own view model, and clears it when the page closes.
- **Pass an id to a screen, never the item.** The list of open screens is saved, so it returns after Android has killed the app. The screen loads the item, so it is always current.
- **No animation between screens.** It would draw two full pages in every frame.

## Components

A component is a function with the name the design gives it.

```kotlin
@Composable
fun PosterCard(item: Item, open: (Item) -> Unit, modifier: Modifier = Modifier) {
    val remote = remember { MutableInteractionSource() }

    Column(
        modifier
            .width(110.dp)
            .clickable(remote, indication = null) { open(item) },
    ) {
        Picture(
            item.poster,
            Modifier
                .size(110.dp, 165.dp)
                .indication(remote, FocusRing(corner = 6.dp)),
        )
        Label(item.name, TextStyles.CardTitle)
        Label(item.year.toString(), TextStyles.CardDetail)
    }
}
```

- **Compose's basic parts only** (`foundation`), no Material. The design has its own look, and Material would add its own shapes, colours and focus effects to remove again.
- **`modifier` is the last parameter, with a default,** and goes on the outermost element. A component knows how it looks; whoever uses it decides where it goes and how it gets the focus.
- **Plain values in, functions out.** Data classes with `val`s let Compose skip a component whose values did not change.

## Lists

| List | Built as |
| --- | --- |
| Movies, TV Shows, See all | `CardGrid`, below |
| Rows on Home | [One element](#rows-on-home) that draws all the rows and their cards |
| Short rows, such as cast and episodes | `CardRow`: a `LazyRow` that keeps the selected card at the left and remembers it by its position, until a measurement says otherwise |

### Grids

Every grid is a `CardGrid`:

```kotlin
CardGrid(movies, Item::id, columns = 7, more = viewModel.movies::more) { movie, modifier ->
    PosterCard(movie, open, modifier)
}
```

```kotlin
/** A grid of cards that keeps the remote's place, also while the page is closed */
@Composable
fun <T : Any> CardGrid(
    items: List<T>,
    key: (T) -> String,
    columns: Int,
    more: () -> Unit,
    card: @Composable (T, Modifier) -> Unit,
) {
    val list = rememberLazyListState()
    val place = rememberSaveable(saver = Place.Saver) { Place() }
    val start = remember(items) { place.startIn(items.map(key)) }
    val focus = remember { FocusRequester() }

    LazyColumn(Modifier.focusRestorer(focus).onFocusChanged { place.inside = it.hasFocus }, list) {
        itemsIndexed(items.chunked(columns)) { row, cards ->
            Row {
                cards.forEachIndexed { column, item ->
                    val index = row * columns + column
                    val first = if (index == start.index) Modifier.focusRequester(focus) else Modifier

                    key(key(item)) {
                        card(item, first.onFocusChanged { if (it.isFocused) place.set(key(item), index) })
                    }
                }
            }
        }
    }

    OnNearEnd(list, more)
    LaunchedEffect(start) {
        withFrameNanos { } // The cards exist from the next frame
        if (start.focus) focus.requestFocus()
    }
}
```

- **Not `LazyVerticalGrid`.** In Compose 1.13 it loses the column when the next row is not on screen yet: Down from the fourth card went 10, 17, then 21 instead of 24. A column of rows does not.
- **`key`** says which item is which, so the focus stays on a film when it changes or moves.
- **`more`** is the list's [`GrowingList.more`](../android-shared/structure.md#big-lists), called when the user comes near the end:

```kotlin
/** Calls more each time the user comes near the end of what is loaded */
@Composable
fun OnNearEnd(list: LazyListState, more: () -> Unit) {
    val latest by rememberUpdatedState(more)
    val near by remember(list) {
        derivedStateOf {
            val shown = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            list.layoutInfo.totalItemsCount - shown < 5
        }
    }
    val rows = list.layoutInfo.totalItemsCount

    LaunchedEffect(near, rows) {
        if (near) latest()
    }
}
```

### Rows on Home

Home's cards widen, and one row takes the place of another while a key is held. With an element for every card this stuttered, so the rows are one element that draws their cards. "Continue watching" is a second one, built the same way. [How it is built, and why](performance.md#an-element-per-card-was-too-slow).

- **Only on Home.** Elsewhere a card is an element, which is less code and works with screen readers by itself.
- **It describes the selected card** and its row to screen readers, since the cards are not elements.
- **What the design asks:** below the top of Home, two rows show. The current one is enlarged, and has details below its selected card. The next one is smaller. The sizes are in the design.
- **A new way of moving needs a new [rehearsal](performance.md#the-first-scrolls-froze).** Otherwise it freezes the first time, on a TV that has not used the app before.
- **Everything moves with one [loop](performance.md#each-key-press-stopped-the-movement).** It jumps to the end when animations are turned off in Android's settings, since only Compose's own animations do that by themselves.

## Focus

The remote moves the focus, and Compose finds the next element by its position. Two things need code of ours:

| What happens | Without our code | With `CardGrid` |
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
class Place(private var key: String = "", private var index: Int = 0) {
    var inside = true

    class Start(val index: Int, val focus: Boolean)

    fun set(key: String, index: Int) {
        this.key = key
        this.index = index
    }

    /** Where to go on in a new list: at the same item, or at the one that took its place */
    fun startIn(keys: List<String>): Start {
        val same = keys.indexOf(key)
        val index = if (same >= 0) same else index.coerceIn(0, maxOf(0, keys.lastIndex))
        return Start(index, inside)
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
- **A page with the bar is a `BarPage`.** It leads the remote between the bar and the page. While a page loads, the remote waits in the bar, and moves into the page unless the user has used the bar meanwhile.
- **Never take the focus from somewhere else.** `inside` is false while the user is on a button, so a list that changes leaves them there.

### Text fields

**OK opens the keyboard, not the focus,** so the remote can pass over a field. Compose does not do this by itself. With `showKeyboardOnFocus = false`, OK does nothing at all, so the field turns it on when OK is pressed, and off when the focus leaves:

```kotlin
var typing by remember { mutableStateOf(false) }

BasicTextField(
    text,
    modifier
        .onFocusChanged { if (!it.isFocused) typing = false }
        .onPreviewKeyEvent {
            if (it.key == Key.DirectionCenter) typing = true
            false
        },
    keyboardOptions = keyboard.copy(showKeyboardOnFocus = typing),
)
```

- **The keyboard covers the lower half of the screen,** and tells Android that it has no height, so Android moves nothing. A form that reaches that far uses `aboveKeyboard()`, which moves it up while the keyboard is open. Its activity has to call `enableEdgeToEdge()`, or Android 14 and older do not tell the page about the keyboard.
- **A password uses `BasicSecureTextField`,** and `remember`, not `rememberTextFieldState`, which would give Android a copy to save.
- **The keyboard's own Enter closes it,** then does what the page's main button does.
- **Test with the remote's keys.** `adb shell input text` types without the keyboard, so it works even when the keyboard never opens.

### The focused look

It belongs to the component, so it is the same on every screen. Cards use `FocusRing`:

```kotlin
/** A white ring around what has the focus, which also grows a little */
data class FocusRing(private val corner: Dp, private val grow: Float = 1.05f) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusNode(interactionSource) { shown ->
        val content = this
        scale(1f + (grow - 1f) * shown) {
            content.drawContent()
            if (shown > 0f) ring(corner, shown)
        }
    }
}

/** It only draws, so moving the focus composes and measures nothing. The look gets how much of it shows, from 0 to 1 */
private class FocusNode(
    private val remote: InteractionSource,
    private val look: ContentDrawScope.(shown: Float) -> Unit,
) : Modifier.Node(), DrawModifierNode {
    private val shown = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            remote.interactions.collectLatest { change ->
                when (change) {
                    is FocusInteraction.Focus -> shown.animateTo(1f, tween(MOVE, easing = Move))
                    is FocusInteraction.Unfocus -> shown.animateTo(0f, tween(MOVE, easing = Move))
                }
            }
        }
    }

    override fun ContentDrawScope.draw() = look(shown.value)
}
```

- **It only draws.** `shown` is read while drawing, so nothing is composed or measured again.
- **The whole card takes the focus,** and passes it to its picture through `remote`. The picture draws the ring and grows. The texts below it use `FocusDrop`, which moves them out of the ring's way.
- **Everything that moves takes `MOVE` milliseconds with the easing `Move`,** both in `ui/Movement.kt`, so a ring, a row and a page move as one.
- **Buttons change their colours instead,** and read `remote.collectIsFocusedAsState()`.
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
- **A component holds no colour and no text size of its own.** It uses a name from `ui/`.
- **One dark theme,** so these are plain objects.
- **What the user reads is in `strings.xml`,** also when it is built from parts, such as "31 min left".
- **The font, Inter, is in the app.** It is not downloaded.

## Drawing cost

A weak TV has to draw each frame in time. Where these come from is in [making the TV app smooth](performance.md).

- **Read what changes in every frame only while drawing:** in `drawBehind`, `graphicsLayer { }` or a draw node. Reading a scroll position while composing rebuilds the page in every frame.
- **One full-screen layer.** A backdrop's gradients are drawn into the picture once, when it loads.
- **Fade with `CompositingStrategy.ModulateAlpha`,** where nothing in the element overlaps.
- **No blur.** The design's glass surfaces blur what is behind them. Use the glass colour without the blur.
- **Ask for a picture at the size it is drawn.**
- **Cut and shade a picture once,** when it loads, with a Coil `Transformation` such as `Cropped`. Clipping or shading it on the page costs a layer in every frame.
- **Measure on the TV, in a release build** with a Baseline Profile. [How](performance.md#measuring-smoothness).

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Navigation 3 | The open screens are a plain list, saved for us; each page keeps its state and its view model | A young library, without anything for TV |
| Compose's basic parts, no Material | No look to undo, and less code in the app | We write our own buttons and text component |
| One grid for every page of cards | The code for focus is written and tested once | A page that mixes kinds of cards needs its own |
| Rows on Home draw their cards | Smooth while a key is held | [Code of our own](performance.md#downsides) for what Compose does for elements |
