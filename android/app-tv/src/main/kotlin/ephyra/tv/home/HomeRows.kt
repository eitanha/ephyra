package ephyra.tv.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import ephyra.core.Item
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.HomeRow
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.Places
import ephyra.tv.ui.Remote
import kotlin.math.abs

/** Where a row starts, in dp from the top: the one before the current row, the current one, the next one and the one after it */
private val Tops = floatArrayOf(-320f, 69f, 360f, 560f)

/** Where the first row looks in on the first screen */
private const val PEEKING = 462f

/** How far the first screen moves up: as far as the first row, so they scroll as one */
val FirstScreenStep = (PEEKING - Tops[1]).dp

/** Only the current row and the next one are there to see */
private val Alphas = floatArrayOf(0f, 1f, 1f, 0f)

/** How far Home moves for one row */
private val RowStep = (Tops[2] - Tops[1]).dp

/**
 * The rows of Home. It shows two: the current one, enlarged, and the next one. On the first screen only the first one looks in.
 *
 * All the rows together are one element that has the focus. Three layers take turns showing them, so going down
 * builds nothing: a layer that has left at the top shows the row that comes in at the bottom.
 */
@Composable
fun HomeRows(
    state: RowsState,
    texts: HomeTexts,
    open: (Item) -> Unit,
    seeAll: (HomeRowType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .onFocusChanged { if (it.isFocused) state.enter() else state.leave() }
            .onKeyEvent(state::move)
            .semantics { contentDescription = state.current?.let { texts.selected(it.name, it.selected, it.withProgress) }.orEmpty() }
            .clickable(null, indication = null) { state.current?.press(open, seeAll) },
    ) {
        repeat(LAYERS) { layer -> Layer(state, layer) }
    }
}

private const val LAYERS = 3

@Composable
private fun Layer(state: RowsState, layer: Int) {
    /** Which row this layer shows now */
    fun number(): Int? {
        val top = state.page.at.toInt()
        return (top until top + LAYERS).firstOrNull { it % LAYERS == layer && state.row(it) != null }
    }

    Spacer(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val number = number()
                alpha = if (number == null) 0f else between(Alphas, 1f, number, state.page.at)
                if (number != null) translationY = between(Tops, PEEKING, number, state.page.at).dp.toPx()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawBehind {
                val number = number() ?: return@drawBehind
                val grown = (1f - abs(number - state.page.at)).coerceIn(0f, 1f)
                state.row(number)?.let { drawRow(it, grown) }
            },
    )
}

/** The value for a row, from the four in [values], while Home is [at] some row or on its way there. [peeking] is the first row's on the first screen */
private fun between(values: FloatArray, peeking: Float, row: Int, at: Float): Float {
    if (at < 1f) return lerp(if (row == 1) peeking else values[3], values[row.coerceAtMost(3)], at)

    val from = row - at + 1 // 0 is the row before the current one
    val index = from.toInt().coerceIn(0, 2)
    return lerp(values[index], values[index + 1], (from - index).coerceIn(0f, 1f))
}

/** [grown] is 1 for the current row, and 0 for one that is [Aside] */
fun DrawScope.drawRow(row: RowState, grown: Float) {
    val aside = row.aside
    val top = lerp(aside.cardsTop, 25.dp, grown).toPx()

    row.title?.apply { draw(48.dp.toPx(), 0f, lerp(aside.titleScale, 1f, grown), color = lerp(aside.color, Colors.Text, grown)) }
    drawCards(row.motion, row.parts, top, grown)
    drawAbout(row, top + CardHeight.toPx() * lerp(aside.scale, CurrentScale, grown) + 10.dp.toPx(), grown)
}

/** What the selected card is about, under it */
private fun DrawScope.drawAbout(row: RowState, top: Float, grown: Float) {
    val shown = row.motion.textShown
    val about = row.parts[row.motion.selected]?.about
    if (shown == 0f || about == null) return

    val under = Offset(row.motion.textLeft(grown), top)
    drawText(about.facts, Colors.CardDetail, under, shown)
    drawText(about.overview, Colors.Secondary, under + Offset(0f, 18.dp.toPx()), shown)
}

/** From the first row, Up leaves to the first screen */
private fun RowsState.move(event: KeyEvent): Boolean {
    val move: () -> Unit = when (event.key) {
        Key.DirectionLeft -> ({ current?.step(-1) })
        Key.DirectionRight -> ({ current?.step(1) })
        Key.DirectionDown -> ({ change(1) })
        Key.DirectionUp -> if (page.selected > 1) ({ change(-1) }) else return false
        else -> return false
    }
    if (event.type == KeyEventType.KeyDown) move()
    return true
}

@Composable
fun rememberRows(rows: List<HomeRow>, places: Places, remote: Remote, texts: HomeTexts): RowsState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val studio = rememberStudio()

    val state = remember(studio, texts, width) {
        RowsState(places, texts, RowTools(scope, remote, studio, density, width), with(density) { RowStep.roundToPx() })
    }
    SideEffect { state.show(rows) }
    LaunchedEffect(state) { state.keepReady() }
    return state
}
