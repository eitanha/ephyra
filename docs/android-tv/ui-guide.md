# Android TV UI guide

**Read when:** writing or changing a TV screen or component.
**Covers:** how UI code is written with Android Views: folders, screens, navigation, components, lists, focus, styling and drawing cost.
**Code in general:** [code guide](../code-guide.md). **What it looks like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p). **Component overview:** [structure.md](structure.md).

**Out of date:** this guide describes Views, and the app is now written in [Compose](structure.md#decisions). Rewrite it before the first real screen, starting from [what made Compose smooth](compose-test.md#what-made-compose-smooth).

## Folders

```text
app-tv/
├─ MainActivity, Screens     creates the screens and moves between them
├─ home/                     one folder per screen: its Fragment and what only it uses
├─ details/
├─ player/
├─ components/               what more than one screen uses: PosterCard, GlassButton, GenreChip
└─ ui/                       the small helpers in this guide
```

A component starts in the folder of its screen, and moves to `components/` when a second screen needs it.

## Screens

A screen is a `Fragment` that connects a layout to a view model. It shows the state and passes on clicks, and decides nothing itself.

```kotlin
class DetailsFragment(
    create: (ItemId) -> DetailsViewModel,
    private val play: (Item) -> Unit,
) : Fragment(R.layout.details) {

    private val viewModel by viewModel { create(requireArguments().getString("item")!!) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val page = DetailsBinding.bind(view)

        showWhileVisible(viewModel.details) { state ->
            page.show(state, play)
        }
    }
}
```

- **Needs come through the constructor.** No screen looks anything up.
- **The view model comes as a function that creates it.** Android must keep the view model while it destroys and rebuilds the screen, so the screen cannot be given a finished one.
- **The binding is a local value,** never a field. A field keeps the old views in memory after the page is left.
- **No base class for screens.** What screens share is a function, such as these two:

```kotlin
/** The screen's view model, created the first time and kept when the screen is rebuilt */
inline fun <reified T : ViewModel> Fragment.viewModel(crossinline create: () -> T): Lazy<T> =
    viewModels { viewModelFactory { initializer { create() } } }

/** Calls show for each new state, while the screen is visible */
fun <T> Fragment.showWhileVisible(state: Flow<T>, show: (T) -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            state.collect { show(it) }
        }
    }
}
```

### What a page shows

Every page handles all of these. They follow from its [`UiState`](../android-shared/structure.md#core-library):

| Value | Error | The page shows |
| --- | --- | --- |
| None | None | Grey shapes where the content will be |
| Yes | None | The content. An empty list says so, and offers a way out |
| Yes | Yes | The content, with a message and "Try again" |
| None | Yes | Only the message and "Try again" |

## Moving between screens

Screens do not know each other. A screen calls a function it was given, such as `open(item)`, and the activity decides what opens.

`Screens` is the one place that creates them:

```kotlin
/** Creates every screen with what it needs */
class Screens(
    private val session: () -> SessionViewModel,
    private val navigator: Navigator,
) : FragmentFactory() {

    override fun instantiate(classLoader: ClassLoader, className: String): Fragment = when (className) {
        HomeFragment::class.java.name -> HomeFragment(
            create = { HomeViewModel(session().library) },
            open = navigator::open,
        )
        DetailsFragment::class.java.name -> DetailsFragment(
            create = { id -> DetailsViewModel(session().library, id) },
            play = navigator::play,
        )
        else -> super.instantiate(classLoader, className)
    }
}
```

```kotlin
class MainActivity : FragmentActivity(), Navigator {
    override fun onCreate(savedInstanceState: Bundle?) {
        supportFragmentManager.fragmentFactory = Screens({ session }, this)
        super.onCreate(savedInstanceState)
        // ...
    }
}
```

- **Set the factory before `super.onCreate`.** Android rebuilds the open screens there after it has killed the app.
- **`session` is passed as a function,** because it does not exist yet at that moment.
- **Pass an id to a screen, never the item.** The screen loads the item, so it is always current, and Android limits how much a screen's arguments may hold.

## Components

A component is a layout plus one function that shows a value in it. It has the name the design gives it.

```kotlin
fun PosterCardBinding.show(item: Item, open: (Item) -> Unit) {
    title.text = item.name
    detail.text = item.year.toString()
    root.setOnClickListener { open(item) }
}
```

- **Layouts are XML, read through view binding.** No `findViewById`, and no data binding: logic belongs in Kotlin.
- **`show` sets everything, every time.** A list reuses the same views for other items, so what is not set still shows the previous item.
- **No subclass of a view** to combine others or to change a look. Write one only to draw or measure something Android cannot.
- **A component knows how it looks, not where it is.** Its position and the space around it belong to the layout that uses it.

## Lists

Every row and grid uses `HorizontalGridView` or `VerticalGridView` from `leanback-grid`, and this one adapter:

```kotlin
/** Shows each value of a list with the same component */
class ComponentAdapter<T : Any, V : ViewBinding>(
    key: (T) -> Any,
    private val create: (LayoutInflater, ViewGroup, Boolean) -> V,
    private val show: V.(T) -> Unit,
) : ListAdapter<T, ComponentHolder<V>>(SameKey(key)) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ComponentHolder(create(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ComponentHolder<V>, position: Int) =
        holder.component.show(getItem(position))
}

class ComponentHolder<V : ViewBinding>(val component: V) : RecyclerView.ViewHolder(component.root)

private class SameKey<T : Any>(private val key: (T) -> Any) : DiffUtil.ItemCallback<T>() {
    override fun areItemsTheSame(old: T, new: T) = key(old) == key(new)
    override fun areContentsTheSame(old: T, new: T) = old == new
}
```

A new list is then one line, not a new class:

```kotlin
val posters = ComponentAdapter(Item::id, PosterCardBinding::inflate) { item -> show(item, open) }
```

- **`key` says which value is which,** so the focus stays on a film when it changes or moves.
- **A long list** calls `more()` on its [`GrowingList`](../android-shared/structure.md#big-lists) when the selected item is near the end.

## Focus

The remote moves the focus, and `leanback-grid` keeps the place in each list. No code of ours remembers or restores it. Android's normal list loses the place:

| What happens | Normal list | `leanback-grid` |
| --- | --- | --- |
| Open a movie, then go back | Jumps to the first movie | Same movie |
| The focused movie leaves the list | Jumps elsewhere | The next movie |
| Scroll far down, then back up | A different movie | Same movie |

It needs three things from us:

- **`setSaveChildrenPolicy(SAVE_ALL_CHILD)`** on the outer list, so each row keeps its own place.
- **The page asks for focus once,** when its content first arrives. A Details page puts it on Play or Resume.
- **A reused row is emptied first.** Otherwise it is compared with another row's movies, and loses its place:

```kotlin
if (row.title != shown) {
    cards.submitList(null)
}
cards.submitList(row.items)
```

### The focused look

It belongs to the component, in XML, so it is the same on every screen. There are no focus listeners for it.

```xml
<LinearLayout
    android:clipChildren="false"
    android:focusable="true" ... >

    <ImageView
        android:id="@+id/picture"
        android:duplicateParentState="true"
        android:foreground="@drawable/focus_ring"
        android:stateListAnimator="@animator/focus_poster" ... />
```

- **The whole card takes the focus.** `duplicateParentState` passes it on to the picture, which draws the ring and grows.
- **`clipChildren="false"`** on the card and on every list around it. Otherwise the enlarged picture is cut off.
- **How much each component grows** is in the design, under "Interaction states: TV".

## Styling

- **Halve the design's sizes.** It is drawn at 1920 × 1080, and Android TV counts that screen as 960 × 540. So 40 becomes `20dp`, and text of 22 becomes `11sp`.
- **Colours, text styles and spacing are named by their role** in the design: `text_detail`, `accent`, `Text.RowTitle`. Not by how they look: `grey_2`, `Text.Bold14`.
- **A layout holds no colour and no text size of its own.** It uses a name from `values/`.
- **What the user reads is in `strings.xml`,** also when it is built from parts, such as "31 min left".
- **One dark theme.** Colours are used directly, without theme attributes.
- **The font, Inter, is in the app.** It is not downloaded.

## Drawing cost

A weak TV has to draw each frame in time. These rules are judgement until they are [measured on a TV](../prototype-plan.md#7-measure).

- **Animate only position, size and transparency.** Anything else makes Android measure or redraw the views on every frame.
- **No blur.** The design's glass surfaces blur what is behind them, which Android Views cannot do by themselves. Use the glass colour without the blur.
- **A shadow only on the focused item.**
- **Few layers.** The page's background is drawn once, by the window. Screens and rows have none of their own.
- **Flat layouts.** A card is one layout with its views in it, not layouts inside layouts.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| `leanback-grid` for every list | The remote's focus works without code of ours | Google now puts its work into Compose, so it may stop being updated |
| XML and view binding, not views built in Kotlin | Layout and look apart from the code, and previews in Android Studio | Two files per component |
| One adapter for every list | No adapter class per list | A list that mixes components needs its own adapter |
