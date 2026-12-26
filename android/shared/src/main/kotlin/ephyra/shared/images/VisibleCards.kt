package ephyra.shared.images

import androidx.compose.ui.unit.Dp
import kotlin.math.ceil

/** Which of [count] cards are on a screen of this [screenWidth] when their row opens, also in part. [edge] is free at both ends of the row */
fun visibleCards(count: Int, cardWidth: Dp, gap: Dp, edge: Dp, screenWidth: Dp): IntRange {
    val fittingCount = ceil((screenWidth - edge) / (cardWidth + gap)).toInt()
    return 0..<minOf(count, fittingCount)
}
