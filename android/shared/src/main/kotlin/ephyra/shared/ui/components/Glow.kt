package ephyra.shared.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import ephyra.shared.ui.theme.Colors

/** A light oval in the middle of a page. It takes these parts of the width and the height */
fun DrawScope.drawGlow(widthFraction: Float, heightFraction: Float) {
    val radiusX = size.width * widthFraction
    val radiusY = size.height * heightFraction
    val colors = arrayOf(0f to Colors.Glow, .5f to Colors.GlowEdge, 1f to Colors.Ground)

    scale(scaleX = radiusX / radiusY, scaleY = 1f) {
        drawCircle(Brush.radialGradient(*colors, radius = radiusY), radius = size.maxDimension / widthFraction) // Also to the corners, when it is narrow
    }
}

/** The soft light behind Details while it loads. It gets weaker from its [center], and is gone at [radiusX] and [radiusY] */
fun DrawScope.drawSoftLight(center: Offset, radiusX: Float, radiusY: Float) = scale(scaleX = radiusX / radiusY, scaleY = 1f, pivot = center) {
    drawCircle(Brush.radialGradient(listOf(Colors.SoftLight, Colors.Ground), center, radiusY), radiusY, center)
}
