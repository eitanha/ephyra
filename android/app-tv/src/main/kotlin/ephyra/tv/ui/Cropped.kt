package ephyra.tv.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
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
 * Cuts a picture to the shape it is drawn in, and darkens it where a text or a logo is on it. This happens once, in the
 * background, when the picture loads. Drawn over the picture instead, every shade is one more layer for the GPU in every frame.
 * [corner] is how round its corners are, as a part of its width. [show] is the part to keep of one that is too high: 0 is its top,
 * and 1 its bottom.
 */
class Cropped(
    private val name: String,
    private vararg val shades: Shade,
    private val corner: Float = 0f,
    private val show: Float = .5f,
) : Transformation() {
    override val cacheKey = "cropped, $name"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = size.width.pxOrElse { input.width }
        val height = size.height.pxOrElse { input.height }
        val picture = createBitmap(width, height)
        val canvas = Canvas(picture)

        canvas.drawPicture(input, width.toFloat(), height.toFloat())
        for (shade in shades) canvas.fill(shade.paint(width.toFloat(), height.toFloat()), width.toFloat(), height.toFloat())
        return picture.toHardwareBitmap()
    }

    private fun Canvas.drawPicture(input: Bitmap, width: Float, height: Float) {
        val place = covering(input, width, height)
        if (corner == 0f) return drawBitmap(input, null, place, Paint(Paint.FILTER_BITMAP_FLAG))

        // Drawn as the paint of a shape and not cut out, since only that gives a smooth edge
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(input, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setRectToRect(RectF(0f, 0f, input.width.toFloat(), input.height.toFloat()), place, Matrix.ScaleToFit.FILL) })
        }
        fill(paint, width, height)
    }

    private fun Canvas.fill(paint: Paint, width: Float, height: Float) =
        drawRoundRect(0f, 0f, width, height, corner * width, corner * width, paint)

    /** As big as it has to be to leave nothing empty */
    private fun covering(input: Bitmap, width: Float, height: Float): RectF {
        val scale = maxOf(width / input.width, height / input.height)
        val left = (width - input.width * scale) / 2
        val top = (height - input.height * scale) * show
        return RectF(left, top, left + input.width * scale, top + input.height * scale)
    }

    private fun Shade.paint(width: Float, height: Float) = Paint(Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG).also { paint ->
        val colors = stops.map { (_, covered) -> Colors.Ground.copy(alpha = covered).toArgb() }.toIntArray()
        val places = stops.map { it.first }.toFloatArray()
        val (toX, toY) = if (across) width to 0f else 0f to height
        paint.shader = LinearGradient(0f, 0f, toX, toY, colors, places, Shader.TileMode.CLAMP)
    }
}
