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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.Featured
import ephyra.shared.features.home.HomeRow
import ephyra.tv.ui.Curtain
import ephyra.tv.ui.Place
import ephyra.tv.ui.Remote
import ephyra.tv.ui.rehearsed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val STEPS = 24

/** The step in which the first card opens, and the one in which the next does */
private const val OPEN = 8
private const val MOVE_ON = 16

/**
 * Draws Home in the ways it looks while moving, a few times after opening, while it stands still. It goes under Home, behind a
 * curtain. A key stops it.
 *
 * The first time the GPU has to draw something in a new way, it needs a program for it. The very first time the app is used, the TV
 * has to build each of them, about 50 ms, and keeps them for later. Without this, that happens during the first moves.
 */
@Composable
fun Rehearsal(featured: Featured, rows: List<HomeRow>, texts: HomeTexts, remote: Remote) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == STEPS || remote.used) return

    val first = rememberActor(rows.first(), texts, Aside.Peeking)
    val next = rememberActor(rows.last(), texts, Aside.Next)

    LaunchedEffect(Unit) {
        snapshotFlow { first.isReady() && next.isReady() }.first { it }
        // A little at a time, so a key that is pressed now does not have to wait for all of it
        while (step < STEPS) {
            step++
            if (step == OPEN) listOf(first, next).forEach { it.motion.enter() }
            if (step == MOVE_ON) listOf(first, next).forEach { it.step(1) }
            delay(60)
        }
    }
    if (step > 0) Stage(featured, first, next, step)
}

@Composable
private fun Stage(featured: Featured, first: RowState, next: RowState, step: Int) {
    val waiting = remember(next) { next.withoutParts() }

    /** Changes every few steps. Each layer has its own rhythm, because the GPU draws things of several layers with one program */
    fun turn(every: Int) = step / every % 2 == 0

    /** From one that stands aside to the current one, and between them */
    fun grown() = (step % 3) * .45f + .1f * (step % 2)

    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        FeaturedPicture(featured.title.backdrop, gone = { .5f })
        Box(Modifier.rehearsed(faded = true, between = turn(1))) { Featured(featured, play = {}, open = {}) }
        Spacer(Modifier.padding(top = 300.dp).rehearsed(faded = turn(1), between = turn(2)).drawBehind { drawRow(first, grown()) })
        Spacer(Modifier.rehearsed(faded = turn(2), between = turn(4)).drawBehind { drawRow(next, grown()) })
        // Cards whose pictures are still on their way
        Spacer(Modifier.rehearsed(faded = turn(4), between = turn(1)).drawBehind { drawCards(next.motion, waiting, top = 0f, grown = 1f) })
        Spacer(Modifier.fillMaxSize().background(Curtain))
    }
}

/** A row that only plays the part of [row]. It listens to a remote that nobody uses, and its place is not kept */
@Composable
private fun rememberActor(row: HomeRow, texts: HomeTexts, aside: Aside): RowState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val studio = rememberStudio()

    val actor = remember {
        val tools = RowTools(scope, Remote(), studio, density, width)
        RowState(texts.row(row.type), row.type == HomeRowType.ContinueWatching, aside, Place(), tools).also { it.show(row) }
    }
    LaunchedEffect(actor) { actor.prepare(actor.motion.visibleCurrent()) }
    return actor
}

private fun RowState.isReady() = title != null && motion.visibleCurrent().all { parts[it]?.done == true }
