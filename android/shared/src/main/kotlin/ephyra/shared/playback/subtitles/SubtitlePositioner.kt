package ephyra.shared.playback.subtitles

import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi

/**
 * Finds where the texts of plain subtitles go, in a player of [width] × [height] pixels. A text without a place of its own is at the
 * bottom, in the middle. None is below [floor], whatever its file says, and those that meet there stand one above the other.
 */
@OptIn(UnstableApi::class)
internal class SubtitlePositioner(private val width: Int, private val height: Int, private var floor: Float) {
    /** For a text of this [textWidth] */
    fun left(cue: Cue, textWidth: Float): Float {
        val preferred = if (cue.position == Cue.DIMEN_UNSET) (width - textWidth) / 2 else cue.position * width - textWidth * anchorFraction(cue.positionAnchor)
        return preferred.coerceIn(0f, maxOf(0f, width - textWidth))
    }

    /** For a text of this [textHeight]. Has to be called once for each, from the oldest to the newest */
    fun top(cue: Cue, textHeight: Float, lineHeight: Float): Float {
        val lowest = floor - textHeight
        val preferred = preferredTop(cue, textHeight, lineHeight)
        if (preferred < lowest) return maxOf(0f, preferred)
        floor = lowest
        return lowest
    }

    /** A file gives a part of the height, or counts lines from the top, or with negative numbers from the bottom */
    private fun preferredTop(cue: Cue, textHeight: Float, lineHeight: Float) = when {
        cue.line == Cue.DIMEN_UNSET -> height.toFloat()
        cue.lineType == Cue.LINE_TYPE_FRACTION -> cue.line * height - textHeight * anchorFraction(cue.lineAnchor)
        cue.line >= 0 -> cue.line * lineHeight
        else -> height - textHeight + (cue.line + 1) * lineHeight
    }

    /** How much of a text is before its [anchor], which is what its place is measured to */
    private fun anchorFraction(anchor: Int) = when (anchor) {
        Cue.ANCHOR_TYPE_END -> 1f
        Cue.ANCHOR_TYPE_MIDDLE -> .5f
        else -> 0f
    }
}
