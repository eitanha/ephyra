package ephyra.shared.features.player

import ephyra.core.Chapter
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.toKotlinDuration

/** Which chapter plays at [position] */
fun List<Chapter>.currentIndex(position: Duration): Int = indexOfLast { it.start.toKotlinDuration() <= position }.coerceAtLeast(0)

/** How much of the chapter with this [index] is over, from 0 to 1 */
fun List<Chapter>.progress(index: Int, position: Duration, duration: Duration): Float {
    val start = this[index].start.toKotlinDuration()
    val end = getOrNull(index + 1)?.start?.toKotlinDuration() ?: duration
    return ((position - start) / (end - start).coerceAtLeast(1.milliseconds)).toFloat().coerceIn(0f, 1f)
}
