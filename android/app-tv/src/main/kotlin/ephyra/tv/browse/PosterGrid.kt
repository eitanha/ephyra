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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Sort
import ephyra.tv.components.line
import ephyra.tv.ui.Colors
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
    private val texts: BrowseTexts,
    private val sizes: GridSizes,
    studio: PosterStudio,
    scope: CoroutineScope,
) {
    val remote = Remote()
    val motion = GridMotion(scope, remote, sizes)
    val parts = GridParts(studio, scope)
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

    /** False when the remote leaves the grid, at its top */
    fun move(key: Key): Boolean {
        when (key) {
            Key.DirectionLeft -> motion.step(-1)
            Key.DirectionRight -> motion.step(1)
            Key.DirectionDown -> motion.change(1)
            else -> if (!motion.change(-1)) return false
        }
        remember()
        return true
    }

    /** What the user reads about the poster with the remote, for screen readers */
    fun describe() = selected?.let { line(it.name, texts.card(it)) }.orEmpty()

    /** Has the posters near the screen ready, for as long as the page is open */
    suspend fun keepReady() = snapshotFlow { motion.plan.lines to near() }.collect { (lines, near) -> parts.prepare(lines, near) }

    /** Asks for more when the remote is past the middle, so that a held key does not reach the end first */
    suspend fun keepGrowing(more: () -> Unit) = snapshotFlow { shown.size to (motion.selected * 2 >= shown.size) }
        .distinctUntilChanged()
        .filter { (size, past) -> size > 0 && past }
        .collect { more() }

    private fun remember() {
        selected?.let { place.set(it.id, motion.selected) }
    }

    /** The lines on the screen, and one more on both sides */
    private fun near(): IntRange {
        val first = motion.plan.firstShown(motion.scroll)
        return (first - 1).coerceAtLeast(0)..(first + 3).coerceAtMost(motion.plan.lines.lastIndex)
    }
}

@Composable
fun rememberGrid(texts: BrowseTexts): GridState {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0) // Its cache is not made for several threads
    val scope = rememberCoroutineScope()
    val height = LocalWindowInfo.current.containerSize.height
    val place = rememberSaveable(saver = Place.Saver) { Place() }

    return remember(context, density, measurer, height, texts) {
        GridState(place, texts, GridSizes(density, height), PosterStudio(context, density, measurer, texts), scope)
    }
}

/**
 * All of a list, by its posters. They are one element that has the focus and draws them itself, as on Home. With an element for
 * each poster, a line took the TV about twice the time that a held key has for it.
 *
 * The layers take turns showing the lines, so going down builds nothing. Each only draws again when it gets another line, or when
 * something changes on it. [up] is for the first line, and says whether the remote could leave.
 */
@Composable
fun PosterGrid(
    state: GridState,
    items: List<Item>,
    sort: Sort,
    more: () -> Unit,
    open: (ItemId) -> Unit,
    modifier: Modifier = Modifier,
    up: () -> Boolean = { false },
) {
    val latest by rememberUpdatedState(more)

    SideEffect { state.show(items, sort) }
    LaunchedEffect(state) { state.keepReady() }
    LaunchedEffect(state) { state.keepGrowing { latest() } }

    Box(Modifier.fillMaxSize()) {
        GridRehearsal(state)
        repeat(LAYERS) { layer -> Layer(state, layer) }
        // Under the header, so that the remote finds the way up
        Spacer(
            modifier
                .padding(top = 114.dp)
                .fillMaxSize()
                .onFocusChanged { if (it.isFocused) state.motion.enter() else state.motion.leave() }
                .onPreviewKeyEvent(state.remote::watch)
                .onKeyEvent { moves(it, state, up) }
                .semantics { contentDescription = state.describe() }
                .clickable(null, indication = null) { state.selected?.let { open(it.id) } },
        )
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(80.dp).drawBehind { drawRect(LowerShade) })
    }
}

private val LowerShade = Brush.verticalGradient(listOf(Colors.Ground.copy(alpha = 0f), Colors.Ground))

private val Arrows = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

private fun moves(event: KeyEvent, state: GridState, up: () -> Boolean) = when {
    event.key !in Arrows -> false
    event.type != KeyEventType.KeyDown -> true
    else -> state.move(event.key) || up()
}

@Composable
private fun Layer(state: GridState, layer: Int) {
    val motion = state.motion

    /** Which line this layer shows now. It changes much less often than the place of the grid */
    val number by remember(state) {
        derivedStateOf {
            val first = motion.plan.firstShown(motion.scroll)
            (first until first + LAYERS).first { it % LAYERS == layer }.takeIf { it <= motion.plan.lines.lastIndex }
        }
    }

    Spacer(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val line = number
                val top = if (line == null) 0 else motion.plan.top(line) - motion.scroll
                translationY = top.toFloat()
                alpha = if (line == null) 0f else (1f + (top - 69.dp.toPx()) / 198.dp.toPx()).coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawBehind { number?.let { line -> motion.plan.lines.getOrNull(line)?.let { drawLine(it, state.parts[line], motion::look) } } },
    )
}
