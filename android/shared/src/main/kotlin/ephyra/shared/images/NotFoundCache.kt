package ephyra.shared.images

import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What was not there when it was asked for, for a minute. After that it may be */
internal class NotFoundCache(private val time: TimeSource = TimeSource.Monotonic) {
    private val notFoundAt = ConcurrentHashMap<Any, TimeMark>()

    operator fun plusAssign(key: Any) {
        notFoundAt.values.removeIf { it.isOld() }
        notFoundAt[key] = time.markNow()
    }

    operator fun contains(key: Any) = notFoundAt[key]?.isOld() == false

    private fun TimeMark.isOld() = elapsedNow() >= 1.minutes
}
