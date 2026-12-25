package ephyra.shared.look

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Which of [count] cards are on a [screen] when their row opens at the card [first]. A row stops at its end, so before one of the
 * last cards there are others. [edge] is free at both ends of the row.
 */
fun cardsOnScreen(count: Int, card: Dp, gap: Dp, edge: Dp, screen: Dp, first: Int = 0): IntRange {
    val step = card + gap
    val furthest = (step * count - gap + edge * 2 - screen).coerceAtLeast(0.dp)
    val left = minOf(step * first, furthest) - edge // Where the screen starts, from the first card

    val from = floor((left - card) / step).toInt() + 1
    val to = ceil((left + screen) / step).toInt() - 1
    return from.coerceAtLeast(0)..to.coerceAtMost(count - 1)
}
