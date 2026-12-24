package ephyra.tv.details

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import coil3.size.Size
import coil3.size.pxOrElse
import coil3.transform.Transformation
import ephyra.core.Person
import ephyra.tv.ui.Colors
import ephyra.tv.ui.FocusDrop
import ephyra.tv.ui.FocusRing
import ephyra.tv.ui.Label
import ephyra.tv.ui.Picture
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.onGpu

private val PersonSize = 100.dp

/** OK does nothing yet, since people have no page */
@Composable
fun PersonCard(person: Person, role: String, modifier: Modifier = Modifier) {
    val remote = remember { MutableInteractionSource() }

    Column(modifier.width(112.dp).focusable(interactionSource = remote).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(PersonSize).indication(remote, FocusRing(PersonSize / 2))) { Portrait(person) }
        Column(Modifier.padding(top = 7.dp).indication(remote, FocusDrop()), Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) {
            Label(person.name, TextStyles.PersonName, Colors.Text, lines = 1)
            Label(role, TextStyles.PersonRole, Colors.Detail, lines = 1)
        }
    }
}

/** The initials until the picture is there, and when there is none */
@Composable
private fun Portrait(person: Person) = Box(
    Modifier.fillMaxSize().background(Colors.Shape, CircleShape).drawWithContent {
        drawContent()
        drawCircle(Colors.PanelFocus, radius = size.minDimension / 2 - .5.dp.toPx(), style = Stroke(1.dp.toPx()))
    },
    Alignment.Center,
) {
    Label(initials(person.name), TextStyles.PersonInitials, Colors.Detail, modifier = Modifier.clearAndSetSemantics { })
    person.picture?.let { Picture(it, DpSize(PersonSize, PersonSize), Modifier.fillMaxSize(), change = HeadAndShoulders) }
}

/** Such as "VG" for Vince Gilligan */
private fun initials(name: String): String {
    val words = name.split(' ').filter { it.isNotEmpty() }
    return listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()).joinToString("") { it.take(1).uppercase() }
}

/**
 * Cuts a circle out of the top of a portrait, with the neck and the shoulders in it.
 *
 * Servers have portraits that are higher than wide and close to the face. As wide as the circle, one shows little more than
 * the face. So it is narrower, and at the sides its edges go on in mirror image. That is only seen around the middle of the
 * circle, where the background is.
 */
private object HeadAndShoulders : Transformation() {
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
        return picture.onGpu()
    }
}
