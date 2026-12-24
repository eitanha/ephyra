package ephyra.tv.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import coil3.size.Size
import coil3.size.pxOrElse
import coil3.transform.Transformation
import ephyra.tv.ui.Colors

/** How dark a picture gets on the way from one side to the other: how far along, from 0 to 1, and how much of the ground covers it */
class Shade(val across: Boolean, vararg val stops: Pair<Float, Float>)

/**
 * Cuts a picture to the shape it is drawn in, and darkens it where a text or a logo is on it. This happens once, in the
 * background, when the picture loads. Drawn over the picture instead, every shade is one more layer for the GPU in every frame.
 */
class Cropped(private val name: String, private vararg val shades: Shade) : Transformation() {
    override val cacheKey = "cropped, $name"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = size.width.pxOrElse { input.width }
        val height = size.height.pxOrElse { input.height }
        val picture = createBitmap(width, height)
        val canvas = Canvas(picture)

        canvas.drawBitmap(input, null, covering(input, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        for (shade in shades) canvas.drawPaint(shade.paint(width.toFloat(), height.toFloat()))
        return picture.onGpu()
    }

    /** Around the middle, as big as it has to be to leave nothing empty */
    private fun covering(input: Bitmap, width: Float, height: Float): RectF {
        val scale = maxOf(width / input.width, height / input.height)
        val left = (width - input.width * scale) / 2
        val top = (height - input.height * scale) / 2
        return RectF(left, top, left + input.width * scale, top + input.height * scale)
    }

    private fun Shade.paint(width: Float, height: Float) = Paint(Paint.DITHER_FLAG).also { paint ->
        val colors = stops.map { (_, covered) -> Colors.Ground.copy(alpha = covered).toArgb() }.toIntArray()
        val places = stops.map { it.first }.toFloatArray()
        val (toX, toY) = if (across) width to 0f else 0f to height
        paint.shader = LinearGradient(0f, 0f, toX, toY, colors, places, Shader.TileMode.CLAMP)
    }
}
