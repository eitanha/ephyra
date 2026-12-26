package ephyra.tv.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Sort
import ephyra.shared.features.browse.BrowseFormatter
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.CardStudio
import ephyra.tv.components.rememberCardStudio
import ephyra.tv.ui.Place
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** One more than can be on the screen at once */
private const val LAYERS = 5

/** All posters of a list, and where the remote is in them */
class GridState(
    private val place: Place,
    private val texts: BrowseFormatter,
    private val sizes: GridSizes,
    studio: CardStudio,
    scope: CoroutineScope,
) {
    val remote = Remote()
    val layers = List(LAYERS) { GridLayer() }
    val motion = GridMotion(scope, remote, sizes, moved = ::turn)
    private val parts = GridParts(studio, texts, scope)
    private var shown by mutableStateOf(emptyList<Item>())

    /** How far the grid has moved up, in pixels. Read only while drawing */
    val scrolled get() = motion.scroll
    val selected get() = shown.getOrNull(motion.selected)
    val column get() = motion.selected - motion.plan.lines[motion.line].first

    /** What the line with the remote shows */
    val current get() = parts[motion.line]

    fun show(items: List<Item>, sort: Sort) {
        if (items == shown) return

        shown = items
        val plan = GridPlan(gridLines(items) { texts.heading(it, sort) }, sizes)
        motion.show(plan, place.startIn(items.map(Item::id)))
        remember()
    }

    /** False when there is no poster in this direction */
    fun move(key: Key): Boolean {
        val moved = when (key) {
            Key.DirectionLeft -> motion.step(-1)
            Key.DirectionRight -> motion.step(1)
            Key.DirectionDown -> motion.change(1)
            else -> motion.change(-1)
        }
        remember()
        return moved
    }

    /** What the user reads about the poster with the remote, for screen readers */
    fun describe() = selected?.let { joinParts(it.name, texts.cardDetail(it)) }.orEmpty()

    /** Asks for more when the remote is past the middle, so that a held key does not reach the end first */
    suspend fun keepGrowing(more: () -> Unit) = snapshotFlow { shown.size to (motion.selected * 2 >= shown.size) }
        .distinctUntilChanged()
        .filter { (size, past) -> size > 0 && past }
        .collect { more() }

    private fun remember() {
        selected?.let { place.set(it.id, motion.selected) }
    }

    /**
     * Gives every layer what it shows now, and has the posters near the screen ready: the lines on it, and one more on both sides.
     * It runs in every frame of a movement, so it sets plain values. With a `derivedStateOf` in each poster, Compose took a third
     * of the main thread's time to find out that nearly nothing had changed.
     */
    private fun turn() {
        val plan = motion.plan
        val first = plan.firstShown(scrolled)

        parts.prepare(plan.lines, (first - 1).coerceAtLeast(0)..(first + 3).coerceAtMost(plan.lines.lastIndex))
        for (number in first until first + LAYERS) {
            val layer = layers[number % LAYERS]
            val line = plan.lines.getOrNull(number)
            layer.shown.show(line, parts[number], motion::look)
            if (line != null) layer.top = plan.top(number) - scrolled
        }
    }
}

/** Takes turns with the others. [top] is where its line is on the screen, in pixels */
class GridLayer {
    val shown = ShownLine()
    var top by mutableIntStateOf(0)
}

@Composable
fun rememberGrid(texts: BrowseFormatter): GridState {
    val density = LocalDensity.current
    val studio = rememberCardStudio()
    val scope = rememberCoroutineScope()
    val height = LocalWindowInfo.current.containerSize.height
    val place = rememberSaveable(saver = Place.Saver) { Place() }

    return remember(density, studio, height, texts) {
        GridState(place, texts, GridSizes(density, height), studio, scope)
    }
}

/**
 * All of a list, by its posters. They are one element that has the focus and draws them itself, as on Home. With an element for
 * each poster, a line took the TV about twice the time that a held key has for it.
 *
 * The layers take turns showing the lines, so going down builds nothing. A [poster][PosterLine] only draws again when it is another
 * one, or when something changes on it.
 *
 * [leave] gets the arrow key that has no poster to go to, and says whether the remote left. When it did not, Up leads to what is
 * over the grid.
 */
@Composable
fun PosterGrid(
    state: GridState,
    items: List<Item>,
    sort: Sort,
    more: () -> Unit,
    open: (ItemId) -> Unit,
    modifier: Modifier = Modifier,
    leave: (Key) -> Boolean = { false },
) {
    val latest by rememberUpdatedState(more)

    SideEffect { state.show(items, sort) }
    LaunchedEffect(state) { state.keepGrowing { latest() } }

    Box(Modifier.fillMaxSize()) {
        GridRehearsal(state)
        state.layers.forEach { Layer(it) }
        // Under the header, so that the remote finds the way up
        Spacer(
            modifier
                .padding(top = GridTop)
                .fillMaxSize()
                .onFocusChanged { if (it.isFocused) state.motion.enter() else state.motion.leave() }
                .onPreviewKeyEvent(state.remote::watch)
                .onKeyEvent { moves(it, state, leave) }
                .semantics { contentDescription = state.describe() }
                .clickable(null, indication = null) { state.selected?.let { open(it.id) } },
        )
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(80.dp).drawBehind { drawRect(LowerShade) })
    }
}

private val LowerShade = Brush.verticalGradient(listOf(Colors.Ground.copy(alpha = 0f), Colors.Ground))

private val Arrows = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

private fun moves(event: KeyEvent, state: GridState, leave: (Key) -> Boolean) = when {
    event.key !in Arrows -> false
    event.type != KeyEventType.KeyDown -> true
    else -> state.move(event.key) || leave(event.key) || event.key != Key.DirectionUp
}

@Composable
private fun Layer(layer: GridLayer) = PosterLine(
    layer.shown,
    Modifier.fillMaxSize().graphicsLayer {
        translationY = layer.top.toFloat()
        alpha = if (layer.shown.line == null) 0f else (1f + (layer.top - GridLanding.toPx()) / LineHeight.toPx()).coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    },
)
