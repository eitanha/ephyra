package ephyra.tv.home

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextPainter
import kotlin.math.roundToInt

/**
 * A [text] that changes its size while it moves, drawn once, [scale] times as big as it was measured. As a text, its letters would
 * have to be made again for every size.
 */
class TextPicture(val text: TextLayoutResult, private val scale: Float = 1f) {
    private val picture = paint()

    fun DrawScope.draw(left: Float, top: Float, grown: Float = 1f, alpha: Float = 1f, color: Color? = null) =
        withTransform({
            translate(left, top)
            scale(grown / scale, grown / scale, Offset.Zero)
        }) {
            drawImage(picture, alpha = alpha, colorFilter = color?.let(ColorFilter::tint))
        }

    private fun paint(): ImageBitmap {
        val width = (text.size.width * scale).roundToInt().coerceAtLeast(1)
        val height = (text.size.height * scale).roundToInt().coerceAtLeast(1)
        val picture = ImageBitmap(width, height)

        val canvas = Canvas(picture)
        canvas.scale(scale, scale)
        TextPainter.paint(canvas, text)
        return picture.asAndroidBitmap().onGpu().asImageBitmap()
    }
}

/** In the GPU's memory from the start, so the first frame that shows it does not have to copy it there */
fun Bitmap.onGpu(): Bitmap = copy(Bitmap.Config.HARDWARE, false) ?: this
