package ephyra.shared.look

import androidx.compose.ui.unit.Dp
import kotlin.math.ceil

/** Which of [count] cards are on a [screen] when their row opens, also in part. [edge] is free at both ends of the row */
fun cardsOnScreen(count: Int, card: Dp, gap: Dp, edge: Dp, screen: Dp): IntRange {
    val fit = ceil((screen - edge) / (card + gap)).toInt()
    return 0..<minOf(count, fit)
}
