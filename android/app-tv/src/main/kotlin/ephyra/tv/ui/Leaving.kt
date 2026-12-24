package ephyra.tv.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Fades by how far it is [gone], from 0 to 1, and moves [up] on the way. It fades what it draws, not a copy of it, which costs less */
fun Modifier.leaves(gone: () -> Float, up: Dp = 0.dp) = graphicsLayer {
    alpha = 1f - gone()
    translationY = -up.toPx() * gone()
    compositingStrategy = CompositingStrategy.ModulateAlpha
}
