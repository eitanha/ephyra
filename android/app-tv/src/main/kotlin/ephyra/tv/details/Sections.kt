package ephyra.tv.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.LetGo
import ephyra.tv.ui.Motion
import ephyra.tv.ui.Parts
import ephyra.tv.ui.Remote
import ephyra.tv.ui.leaves
import ephyra.tv.ui.rememberParts
import kotlinx.coroutines.CoroutineScope

/** How many rows of a section the remote can be in, at most: the seasons and the episodes */
private const val ROWS = 2

/** The section with the remote starts here */
private val Landing = 36.dp

/** [content] gets the page's remote, the modifier of each of its rows, by the row's number, and how far the page has left its top, from 0 to 1 */
class Section(val content: @Composable (remote: Remote, row: (Int) -> Modifier, below: () -> Float) -> Unit)

/**
 * A page with a [top] and sections under it, which Down goes through one at a time. The one with the remote moves up to the
 * top, and what is above it fades. [topHeight] is where the first section starts. The picture [behind] gets how much of the top
 * is gone, from 0 to 1.
 */
@Composable
fun Sections(
    topHeight: Dp,
    sections: List<Section>,
    modifier: Modifier = Modifier,
    behind: @Composable (gone: () -> Float) -> Unit,
    top: @Composable (row: (Int) -> Modifier) -> Unit,
) {
    val parts = rememberParts()
    val state = rememberSections(parts, sections.size)
    val shown = onePerFrame(sections.size, first = state.current)
    val gone = { state.at.coerceAtMost(1f) }

    fun row(section: Int, row: Int) = with(parts) { Modifier.part(section * ROWS + row) }

    with(parts) {
        Box(modifier.fillMaxSize().onPreviewKeyEvent(state.remote::watch).parts()) {
            behind(gone)
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .graphicsLayer { translationY = -state.scrolled },
            ) {
                Box(Modifier.fillMaxWidth().height(topHeight).drawWithContent { hold(state) }.fades(state, 0)) { top { row(0, it) } }

                sections.take(shown).forEachIndexed { index, section ->
                    val number = index + 1
                    Box(Modifier.onPlaced { state.place(number, it.positionInParent().y) }.padding(bottom = 28.dp).fades(state, number)) {
                        section.content(state.remote, { row(number, it) }, gone)
                    }
                }
            }
            if (sections.isNotEmpty()) MoreBelow(Modifier.align(Alignment.BottomCenter), gone)
        }
    }
}

/** What the loop moves by for one section */
private const val STEP = 1000

/** 0 is the top of the page, and the sections count from 1 */
private class SectionsState(private val parts: Parts, private val landing: Float, scope: CoroutineScope) : LetGo {
    val remote = Remote()
    private val motion = Motion("page", scope, remote)
    private val tops = mutableStateMapOf<Int, Float>()
    var count = 0

    /** The one with the remote */
    val current get() = parts.last / ROWS

    /** Where the page is now. 1.5 is halfway from the first section to the second. Read only while drawing */
    val at get() = motion.place / STEP.toFloat()

    /** How far the page has moved up, in pixels */
    val scrolled: Float
        get() {
            val above = at.toInt()
            return lerp(goal(above), goal(above + 1), at - above)
        }

    init {
        remote.page = this
        motion.jump(current * STEP)
    }

    fun place(section: Int, top: Float) {
        tops[section] = top
    }

    /** Goes to the section with the remote. One loop, so a held key does not stop the page for each of them */
    fun follow() {
        val to = current * STEP
        if (to == motion.place && !motion.isMoving) return

        val spec = when {
            remote.held && to != motion.place && current in 1 until count -> motion.steady(to, STEP)
            remote.held || motion.isMoving -> motion.slowDown(to)
            else -> motion.once()
        }
        motion.move(to, spec)
    }

    override fun letGo() = follow()

    private fun goal(section: Int) = if (section == 0) 0f else (tops[section] ?: landing) - landing
}

@Composable
private fun rememberSections(parts: Parts, count: Int): SectionsState {
    val landing = with(LocalDensity.current) { Landing.toPx() }
    val scope = rememberCoroutineScope()
    val state = remember(parts, landing) { SectionsState(parts, landing, scope) }

    SideEffect { state.count = count }
    LaunchedEffect(state) { snapshotFlow { state.current }.collect { state.follow() } }
    return state
}

/** Builds a page in several frames when it opens, since everything at once takes the TV longer than one */
@Composable
private fun onePerFrame(count: Int, first: Int): Int {
    var shown by remember { mutableIntStateOf(first) }

    LaunchedEffect(count) {
        while (shown < count) {
            withFrameNanos { }
            shown++
        }
    }
    return shown
}

/** Gone once the page is at the section after it */
private fun Modifier.fades(state: SectionsState, section: Int) = leaves({ (state.at - section).coerceIn(0f, 1f) })

/** The top only moves a little while it fades. Drawn there, not placed there: the remote still finds it above the first section */
private fun ContentDrawScope.hold(state: SectionsState) =
    translate(top = state.scrolled - 80.dp.toPx() * state.at) { this@hold.drawContent() }

/** The lower edge of the screen gets darker, under the arrow */
private val Edge = Brush.verticalGradient(listOf(Colors.Ground.copy(alpha = 0f), Colors.Ground.copy(alpha = .85f)))

/** Says that there is more under the edge of the screen */
@Composable
private fun MoreBelow(modifier: Modifier, gone: () -> Float) {
    Box(
        modifier.fillMaxWidth().height(55.dp).leaves(gone).drawBehind { drawRect(Edge) }.padding(bottom = 10.dp),
        Alignment.BottomCenter,
    ) {
        Box(
            Modifier.size(24.dp).drawBehind {
                drawCircle(Colors.EdgeScrim)
                drawCircle(Colors.ScrimLine, radius = size.minDimension / 2 - .25.dp.toPx(), style = Stroke(.5.dp.toPx()))
            },
            Alignment.Center,
        ) {
            Icon(R.drawable.ic_down, Colors.Text)
        }
    }
}
