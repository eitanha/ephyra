package ephyra.tv.home

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import ephyra.shared.home.Featured
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.tv.components.Backdrop
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Place
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val STEPS = 24

/** The step in which the first card opens, and the one in which the next does */
private const val OPEN = 8
private const val MOVE_ON = 16

/**
 * Draws Home in the ways it looks while moving, a few times after opening, while it stands still. It is behind the backdrop, where
 * nobody sees it, so it starts when the backdrop is [covering]. A key stops it.
 *
 * The first time the GPU has to draw something in a new way, it needs a program for it. The very first time the app is used, the TV
 * has to build each of them, about 50 ms, and keeps them for later. Without this, that happens during the first moves.
 */
@Composable
fun Rehearsal(home: Home, texts: HomeTexts, remote: Remote, covering: () -> Boolean) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val featured = home.featured
    if (step == STEPS || remote.used || featured == null) return

    val first = rememberActor(home.rows.first(), texts, 1f)
    val next = rememberActor(home.rows.last(), texts, CurrentScale)

    LaunchedEffect(Unit) {
        snapshotFlow { covering() && first.isReady() && next.isReady() }.first { it }
        // A little at a time, so a key that is pressed now does not have to wait for all of it
        while (step < STEPS) {
            step++
            if (step == OPEN) listOf(first, next).forEach { it.motion.enter() }
            if (step == MOVE_ON) listOf(first, next).forEach { it.step(1) }
            delay(60)
        }
    }
    if (step > 0) Stage(featured, texts, first, next, step)
}

@Composable
private fun Stage(featured: Featured, texts: HomeTexts, first: RowState, next: RowState, step: Int) {
    val waiting = remember(next) { next.withoutParts() }

    /** Changes every few steps. Each layer has its own rhythm, because the GPU draws things of several layers with one program */
    fun turn(every: Int) = step / every % 2 == 0

    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        featured.about.backdrop?.let { Backdrop(it, ForText, gone = { .5f }) }
        Box(Modifier.drawn(faded = true, between = turn(1)).padding(top = 74.dp)) { Featured(featured, play = {}, open = {}) }
        Spacer(
            Modifier.drawn(faded = turn(1), between = turn(2)).drawBehind { drawCards(first.motion, first.parts, 368.dp.toPx()) },
        )
        Spacer(
            Modifier.drawn(faded = turn(2), between = turn(4)).drawBehind { drawRow(next, grown = (step % 3) * .45f + .1f * (step % 2)) },
        )
        // Cards whose pictures are still on their way
        Spacer(Modifier.drawn(faded = turn(4), between = turn(1)).drawBehind { drawCards(next.motion, waiting) })
        // Not one plain color: the GPU would leave out everything that is under that
        if (featured.about.backdrop == null) Spacer(Modifier.fillMaxSize().background(Curtain))
    }
}

private val Curtain = Brush.verticalGradient(listOf(Colors.Ground, Colors.Ground.copy(red = 0f)))

/** While moving, the edges are [between] two pixels. Those are other programs too, both for what is faded and for what is not */
private fun Modifier.drawn(faded: Boolean, between: Boolean) = fillMaxSize().graphicsLayer {
    alpha = if (faded) .5f else 1f
    translationY = if (between) .4f else 0f
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** A row that only plays the part of [row]. It listens to a remote that nobody uses, and its place is not kept */
@Composable
private fun rememberActor(row: HomeRow, texts: HomeTexts, scale: Float): RowState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val studio = rememberStudio()

    val actor = remember {
        val isFirst = scale == 1f
        val style = CardStyle(scale, withProgress = row.title == RowTitle.ContinueWatching, withAbout = !isFirst)
        val small = RowSizes(density, if (isFirst) 1f else NextScale, width)
        val tools = RowTools(scope, Remote(), studio, RowSizes(density, scale, width), small)
        RowState(texts.row(row.title), style, Place(), tools).also { it.show(row.items) }
    }
    LaunchedEffect(actor) { actor.prepare(actor.motion.visibleCurrent()) }
    return actor
}

private fun RowState.isReady() = title != null && motion.visibleCurrent().all { parts[it]?.done == true }
