package ephyra.shared.player

import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.withTranslation
import androidx.core.view.isInvisible
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import ephyra.shared.R
import ephyra.shared.look.MOVE
import ephyra.shared.look.Move

/** The size of the letters and what is free below them, as parts of the player's height, and the least size in sp */
private const val SIZE = .05f
private const val LOW = .07f
private const val LEAST = 22f

/** A window that is higher than this part of its width has black above and below the film, which does not make the letters bigger */
private const val HIGHEST = 10 / 16f

/** The height of a line, as a part of the letters' size */
private const val LINE = 1.3f

/** How much of the player's width a line takes. That is about 42 letters */
private const val WIDTH = .64f

/** The soft black blur behind the letters, even on all sides, as a part of their size. It counts as it does in the design, which is CSS */
private const val BLUR = .19f

/**
 * What else is on the page with the subtitles. While the controls are [shown], which are this [high], they are above them. While the user
 * is [seeking] there are none, since the preview shows another moment. In a [small] window they can be tiny
 */
data class SubtitleRoom(val high: Dp, val shown: Boolean, val seeking: Boolean, val small: Boolean = false)

/** The texts of plain subtitles as the design wants them, which Media3 cannot draw. For the whole player, not only the picture */
@Composable
fun PlainSubtitles(player: Player, room: SubtitleRoom, modifier: Modifier = Modifier) {
    val raised by animateFloatAsState(if (room.shown) 1f else 0f, tween(MOVE, easing = Move))
    val controls = with(LocalDensity.current) { room.high.toPx() }

    AndroidView(
        factory = { PlainSubtitlesView(it, player) },
        modifier,
        update = {
            it.isInvisible = room.seeking
            it.show(controls, raised, room.small)
        },
    )
}

@OptIn(UnstableApi::class)
private class PlainSubtitlesView(context: Context, private val player: Player) : View(context), Player.Listener {
    private class Text(val cue: Cue, val layout: StaticLayout) {
        val lines = 0 until layout.lineCount
        val left = lines.minOf(layout::getLineLeft)
        val width = lines.maxOf(layout::getLineRight) - left
    }

    private val letters = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = subtitleFont(resources)
        color = Color.WHITE
    }
    private val line get() = LINE * letters.textSize
    private var texts = emptyList<Text>()
    private var small = false
    private var controls = 0f
    private var raised = 0f

    /** [raised] says how far they are on their way up to the top of the [controls], from 0 to 1. In a [small] window they can get tiny */
    fun show(controls: Float, raised: Float, small: Boolean) {
        val resized = this.small != small
        this.controls = controls
        this.raised = raised
        this.small = small
        if (resized) lay() else invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player.addListener(this)
        lay()
    }

    override fun onDetachedFromWindow() {
        player.removeListener(this)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = lay()

    override fun onCues(cueGroup: CueGroup) = lay()

    /** Measures the texts, so that nothing is left for [onDraw] but to draw them */
    private fun lay() {
        val least = if (small) 1f else TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LEAST, resources.displayMetrics)
        letters.textSize = maxOf(least, SIZE * minOf(height.toFloat(), HIGHEST * width))
        letters.setShadowLayer(radius(BLUR * letters.textSize), 0f, 0f, Color.BLACK)
        texts = player.currentCues.cues.filter { !it.text.isNullOrBlank() }.map { Text(it, layout(it)) }
        invalidate()
    }

    private fun layout(cue: Cue): StaticLayout {
        val text = requireNotNull(cue.text)
        val width = (WIDTH * width).toInt()

        return StaticLayout.Builder.obtain(text, 0, text.length, letters, width)
            .setAlignment(cue.textAlignment ?: Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(line - letters.fontSpacing, 1f)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .setIncludePad(false)
            .build()
    }

    override fun onDraw(canvas: Canvas) {
        val low = LOW * height
        val places = SubtitlePlaces(width, height, floor = height - lerp(low, maxOf(low, controls), raised))
        for (text in texts) {
            val left = places.left(text.cue, text.width) - text.left
            val top = places.top(text.cue, text.lines.count() * line, line)
            canvas.withTranslation(left, top + (line - letters.fontSpacing) / 2) { text.layout.draw(this) }
        }
    }
}

/** Figtree, with Inter for the alphabets it lacks. What Inter lacks too comes from the device */
private fun subtitleFont(resources: Resources): Typeface {
    fun font(id: Int) = Font.Builder(resources, id).build()
    val figtree = FontFamily.Builder(font(R.font.figtree_semibold)).addFont(font(R.font.figtree_semibold_italic)).build()
    val inter = FontFamily.Builder(font(R.font.inter_semibold)).build()

    return Typeface.CustomFallbackBuilder(figtree)
        .addCustomFallback(inter)
        .setStyle(FontStyle(FontStyle.FONT_WEIGHT_SEMI_BOLD, FontStyle.FONT_SLANT_UPRIGHT))
        .setSystemFallback("sans-serif")
        .build()
}

/** What Android calls the radius of a shadow that has this [blur] in CSS */
private fun radius(blur: Float) = maxOf(.1f, (blur / 2 - .5f) / .57735f)
