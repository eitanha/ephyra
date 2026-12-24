package ephyra.tv.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.tv.ui.Curtain
import ephyra.tv.ui.rehearsed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val STEPS = 16

/**
 * Draws posters in the ways they look while the grid moves, once after opening, for the same reason as on Home. It goes under
 * the grid, behind a curtain. A key stops it.
 */
@Composable
fun GridRehearsal(state: GridState) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == STEPS || state.remote.used) return

    LaunchedEffect(Unit) {
        snapshotFlow { state.current?.done == true }.first { it }
        while (step < STEPS) {
            step++
            delay(60)
        }
    }
    state.current?.let { if (step > 0) Stage(it, step) }
}

/** One line with everything, and one that still loads. Each has its own rhythm, because the GPU draws several with one program */
@Composable
private fun Stage(parts: LineParts, step: Int) {
    fun turn(every: Int) = step / every % 2 == 0
    fun look(index: Int) = if (index % 2 == 0) step % 3 * .5f else 0f

    val ready = remember { ShownLine() }
    val loading = remember { ShownLine() }
    SideEffect {
        ready.show(parts.line, parts, ::look)
        loading.show(parts.line, null, ::look)
    }
    PosterLine(ready, Modifier.rehearsed(faded = turn(1), between = turn(2)))
    PosterLine(loading, Modifier.padding(top = 224.dp).rehearsed(faded = turn(2), between = turn(1)))
    Spacer(Modifier.fillMaxSize().background(Curtain))
}
