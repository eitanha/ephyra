package ephyra.shared.playback.subtitles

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
import androidx.compose.ui.unit.sp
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

/** The size of the letters and what is free below them, as parts of the player's height, and the least size of the letters */
private const val TEXT_SIZE = .05f
private const val BOTTOM_MARGIN = .07f
private val MIN_TEXT_SIZE = 22.sp

/** A window that is higher than this part of its width has black above and below the film, which does not make the letters bigger */
private const val MAX_HEIGHT_RATIO = 10 / 16f

/** The height of a line, as a part of the letters' size */
private const val LINE_HEIGHT = 1.3f

/** How much of the player's width a line takes. That is about 42 letters */
private const val TEXT_WIDTH = .64f

/** The soft black blur behind the letters, even on all sides, as a part of their size. It counts as it does in the design, which is CSS */
private const val SHADOW_BLUR = .19f

/**
 * What else is on the page with the subtitles. While the controls are visible, the subtitles are above them. While the user is seeking
 * there are none, since the preview shows another moment. In a small window they can be tiny
 */
data class SubtitleArea(val controlsHeight: Dp, val areControlsVisible: Boolean, val isSeeking: Boolean, val isInSmallWindow: Boolean = false)

/** The texts of plain subtitles as the design wants them, which Media3 cannot draw. For the whole player, not only the picture */
@Composable
fun TextSubtitles(player: Player, area: SubtitleArea, modifier: Modifier = Modifier) {
    val raisedFraction by animateFloatAsState(if (area.areControlsVisible) 1f else 0f, tween(MOVE, easing = Move))
    val controlsHeight = with(LocalDensity.current) { area.controlsHeight.toPx() }

    AndroidView(
        factory = { TextSubtitlesView(it, player) },
        modifier,
        update = {
            it.isInvisible = area.isSeeking
            it.update(controlsHeight, raisedFraction, area.isInSmallWindow)
        },
    )
}

@OptIn(UnstableApi::class)
private class TextSubtitlesView(context: Context, private val player: Player) : View(context), Player.Listener {
    private class Text(val cue: Cue, val layout: StaticLayout) {
        val lines = 0 until layout.lineCount
        val left = lines.minOf(layout::getLineLeft)
        val width = lines.maxOf(layout::getLineRight) - left
    }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = subtitleFont(resources)
        color = Color.WHITE
    }
    private val lineHeight get() = LINE_HEIGHT * textPaint.textSize
    private var texts = emptyList<Text>()
    private var isInSmallWindow = false
    private var controlsHeight = 0f
    private var raisedFraction = 0f

    /** [raisedFraction] says how far they are on their way up to the top of the controls, from 0 to 1 */
    fun update(controlsHeight: Float, raisedFraction: Float, isInSmallWindow: Boolean) {
        val isSizeChanged = this.isInSmallWindow != isInSmallWindow
        this.controlsHeight = controlsHeight
        this.raisedFraction = raisedFraction
        this.isInSmallWindow = isInSmallWindow
        if (isSizeChanged) measureTexts() else invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player.addListener(this)
        measureTexts()
    }

    override fun onDetachedFromWindow() {
        player.removeListener(this)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = measureTexts()

    override fun onCues(cueGroup: CueGroup) = measureTexts()

    /** Measures the texts, so that nothing is left for [onDraw] but to draw them */
    private fun measureTexts() {
        val minTextSize = if (isInSmallWindow) 1f else TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MIN_TEXT_SIZE.value, resources.displayMetrics)
        textPaint.textSize = maxOf(minTextSize, TEXT_SIZE * minOf(height.toFloat(), MAX_HEIGHT_RATIO * width))
        textPaint.setShadowLayer(shadowRadius(SHADOW_BLUR * textPaint.textSize), 0f, 0f, Color.BLACK)
        texts = player.currentCues.cues.filter { !it.text.isNullOrBlank() }.map { Text(it, layout(it)) }
        invalidate()
    }

    private fun layout(cue: Cue): StaticLayout {
        val text = requireNotNull(cue.text)
        val width = (TEXT_WIDTH * width).toInt()

        return StaticLayout.Builder.obtain(text, 0, text.length, textPaint, width)
            .setAlignment(cue.textAlignment ?: Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(lineHeight - textPaint.fontSpacing, 1f)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .setIncludePad(false)
            .build()
    }

    override fun onDraw(canvas: Canvas) {
        val bottomMargin = BOTTOM_MARGIN * height
        val positioner = SubtitlePositioner(width, height, floor = height - lerp(bottomMargin, maxOf(bottomMargin, controlsHeight), raisedFraction))
        for (text in texts) {
            val left = positioner.left(text.cue, text.width) - text.left
            val top = positioner.top(text.cue, text.lines.count() * lineHeight, lineHeight)
            canvas.withTranslation(left, top + (lineHeight - textPaint.fontSpacing) / 2) { text.layout.draw(this) }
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
private fun shadowRadius(blur: Float) = maxOf(.1f, (blur / 2 - .5f) / .57735f)
