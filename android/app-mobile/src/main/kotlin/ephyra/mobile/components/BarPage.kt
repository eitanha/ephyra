package ephyra.mobile.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.look.Colors
import ephyra.shared.look.MOVE
import ephyra.shared.look.Move
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A page with a [bar] over its top. The bar leaves while the user scrolls down and comes back as soon as they scroll up, so the other
 * pages are never far away. The [content] keeps its [height] free above it. When the page [shows] something else, that starts at its top,
 * so the bar is there again.
 */
@Composable
fun BarPage(bar: @Composable () -> Unit, height: Dp = sizes().bar, shows: Any? = null, content: @Composable () -> Unit) {
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    val whole = with(LocalDensity.current) { height.toPx() } + statusBar
    val scope = rememberCoroutineScope()
    val leaving = remember(whole, shows, scope) { Leaving(whole, scope) }

    Box(Modifier.fillMaxSize().background(Colors.Ground).nestedScroll(leaving)) {
        content()
        Box(
            Modifier
                .graphicsLayer { translationY = -leaving.gone }
                .background(Colors.Ground)
                .pointerInput(Unit) {} // A finger beside its buttons must not reach the page below it
                .statusBarsPadding()
                .padding(sideEdges())
                .fillMaxWidth()
                .height(height),
        ) { bar() }
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Colors.EdgeScrim))
    }
}

/** Follows the page as far as it scrolls, up to the [whole] height of the bar */
private class Leaving(private val whole: Float, private val scope: CoroutineScope) : NestedScrollConnection {
    /** Read only while drawing */
    var gone by mutableFloatStateOf(0f)
        private set
    private var settling: Job? = null

    /** Pulling down at the top brings it back too, since a page can get shorter while the bar is gone */
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        settling?.cancel()
        gone = (gone - consumed.y - maxOf(available.y, 0f)).coerceIn(0f, whole)
        return Offset.Zero
    }

    /** It never stays halfway. The page does not wait for it: a page that is pulled beyond its end stays stretched until this returns */
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        settling = scope.launch { settle() }
        return Velocity.Zero
    }

    private suspend fun settle() =
        animate(gone, if (gone < whole / 2) 0f else whole, animationSpec = tween(MOVE, easing = Move)) { value, _ -> gone = value }
}
