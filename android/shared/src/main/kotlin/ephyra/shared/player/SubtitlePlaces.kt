package ephyra.shared.player

import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi

/**
 * Finds where the texts of plain subtitles go, in a player of [width] × [height] pixels. A text without a place of its own is at the
 * bottom, in the middle. None is below [floor], whatever its file says, and those that meet there stand one above the other.
 */
@OptIn(UnstableApi::class)
internal class SubtitlePlaces(private val width: Int, private val height: Int, private var floor: Float) {
    /** For a [text] this wide */
    fun left(cue: Cue, text: Float): Float {
        val wanted = if (cue.position == Cue.DIMEN_UNSET) (width - text) / 2 else cue.position * width - text * before(cue.positionAnchor)
        return wanted.coerceIn(0f, maxOf(0f, width - text))
    }

    /** For a [text] this high, with lines of the height [line]. Has to be called once for each, from the oldest to the newest */
    fun top(cue: Cue, text: Float, line: Float): Float {
        val lowest = floor - text
        val wanted = wantedTop(cue, text, line)
        if (wanted < lowest) return maxOf(0f, wanted)
        floor = lowest
        return lowest
    }

    /** A file gives a part of the height, or counts lines from the top, or with negative numbers from the bottom */
    private fun wantedTop(cue: Cue, text: Float, line: Float) = when {
        cue.line == Cue.DIMEN_UNSET -> height.toFloat()
        cue.lineType == Cue.LINE_TYPE_FRACTION -> cue.line * height - text * before(cue.lineAnchor)
        cue.line >= 0 -> cue.line * line
        else -> height - text + (cue.line + 1) * line
    }

    /** How much of a text is before its [anchor], which is what its place is measured to */
    private fun before(anchor: Int) = when (anchor) {
        Cue.ANCHOR_TYPE_END -> 1f
        Cue.ANCHOR_TYPE_MIDDLE -> .5f
        else -> 0f
    }
}
