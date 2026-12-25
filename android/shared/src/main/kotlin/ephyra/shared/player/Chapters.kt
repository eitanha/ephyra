package ephyra.shared.player

import ephyra.core.Chapter

/** Which chapter plays at [positionMs] */
fun List<Chapter>.current(positionMs: Long): Int = indexOfLast { it.startMs.toLong() <= positionMs }.coerceAtLeast(0)

/** How much of the chapter with this [index] is over, from 0 to 1 */
fun List<Chapter>.progress(index: Int, positionMs: Long, lengthMs: Long): Float {
    val start = this[index].startMs.toLong()
    val end = getOrNull(index + 1)?.startMs?.toLong() ?: lengthMs
    return ((positionMs - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}
