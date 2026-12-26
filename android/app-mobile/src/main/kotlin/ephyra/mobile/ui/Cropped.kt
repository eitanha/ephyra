package ephyra.mobile.ui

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
import ephyra.shared.images.toHardwareBitmap
import ephyra.shared.ui.theme.Colors

/** How dark a picture gets on the way from one side to the other: how far along, from 0 to 1, and how much of the ground covers it */
class Shade(val across: Boolean, vararg val stops: Pair<Float, Float>)

/**
 * Cuts a picture to the place it is drawn in, and darkens it where a text or a logo is on it. This happens once, in the background,
 * when the picture loads. [show] is the part to keep of one that is too high: 0 is its top, and 1 its bottom.
 */
class Cropped(private val name: String, private vararg val shades: Shade, private val show: Float = .5f) : Transformation() {
    override val cacheKey = "cropped, $name"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val picture = createBitmap(size.width.pxOrElse { input.width }, size.height.pxOrElse { input.height })
        val canvas = Canvas(picture)

        canvas.drawBitmap(input, null, covering(input, canvas), Paint(Paint.FILTER_BITMAP_FLAG))
        for (shade in shades) canvas.drawPaint(shade.paint(canvas))
        return picture.toHardwareBitmap()
    }

    /** As big as it has to be to leave nothing empty */
    private fun covering(input: Bitmap, canvas: Canvas): RectF {
        val scale = maxOf(canvas.width.toFloat() / input.width, canvas.height.toFloat() / input.height)
        val left = (canvas.width - input.width * scale) / 2
        val top = (canvas.height - input.height * scale) * show
        return RectF(left, top, left + input.width * scale, top + input.height * scale)
    }

    private fun Shade.paint(canvas: Canvas) = Paint(Paint.DITHER_FLAG).also { paint ->
        val colors = stops.map { (_, covered) -> Colors.Ground.copy(alpha = covered).toArgb() }.toIntArray()
        val places = stops.map { it.first }.toFloatArray()
        val (toX, toY) = if (across) canvas.width.toFloat() to 0f else 0f to canvas.height.toFloat()
        paint.shader = LinearGradient(0f, 0f, toX, toY, colors, places, Shader.TileMode.CLAMP)
    }
}
