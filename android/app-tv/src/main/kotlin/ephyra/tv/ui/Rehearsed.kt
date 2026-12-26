package ephyra.tv.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import ephyra.shared.ui.theme.Colors

/** Hides a rehearsal. Not one plain color: the GPU would leave out everything that is under that */
val Curtain = Brush.verticalGradient(listOf(Colors.Ground, Colors.Ground.copy(red = 0f)))

/**
 * Draws a part of a page the way it looks while it moves. Then the edges are [between] two pixels, and the GPU has programs of
 * their own for those, both for what is [faded] and for what is not.
 */
fun Modifier.rehearsed(faded: Boolean, between: Boolean) = fillMaxSize().graphicsLayer {
    alpha = if (faded) .5f else 1f
    translationY = if (between) .4f else 0f
    compositingStrategy = CompositingStrategy.ModulateAlpha
}
