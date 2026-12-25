package ephyra.shared.look

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale

/** A light oval in the middle of a page, as [wide] and [high] as a part of it */
fun DrawScope.glow(wide: Float, high: Float) {
    val (across, down) = size.width * wide to size.height * high
    val colors = arrayOf(0f to Colors.Glow, .5f to Colors.GlowEdge, 1f to Colors.Ground)

    scale(scaleX = across / down, scaleY = 1f) {
        drawCircle(Brush.radialGradient(*colors, radius = down), radius = size.maxDimension / wide) // Also to the corners, when it is narrow
    }
}

/** The soft light behind Details while it loads. Its middle is [at], and it is gone [across] to the sides and [down] from there */
fun DrawScope.softLight(at: Offset, across: Float, down: Float) = scale(scaleX = across / down, scaleY = 1f, pivot = at) {
    drawCircle(Brush.radialGradient(listOf(Colors.SoftLight, Colors.Ground), at, down), down, at)
}
