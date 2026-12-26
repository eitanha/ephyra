package ephyra.shared.look

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import coil3.size.Size
import coil3.size.pxOrElse
import coil3.transform.Transformation
import ephyra.shared.images.toHardwareBitmap

/**
 * Cuts a circle out of the top of a portrait, with the neck and the shoulders in it.
 *
 * Servers have portraits that are higher than wide and close to the face. As wide as the circle, one shows little more than
 * the face. So it is narrower, and at the sides its edges go on in mirror image. That is only seen around the middle of the
 * circle, where the background is.
 */
object HeadAndShoulders : Transformation() {
    private const val WIDTH = .82f

    override val cacheKey = "head and shoulders"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val circle = size.width.pxOrElse { input.width }
        val scale = maxOf(circle * WIDTH / input.width, circle.toFloat() / input.height)
        val place = Matrix().apply {
            setScale(scale, scale)
            postTranslate((circle - input.width * scale) / 2, 0f)
        }
        val portrait = BitmapShader(input, Shader.TileMode.MIRROR, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = portrait }

        val picture = createBitmap(circle, circle)
        Canvas(picture).drawCircle(circle / 2f, circle / 2f, circle / 2f, paint)
        return picture.toHardwareBitmap()
    }
}
