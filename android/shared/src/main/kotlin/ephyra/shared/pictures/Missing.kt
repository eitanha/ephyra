package ephyra.shared.pictures

import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What was not there when it was asked for, for a minute. After that it may be */
internal class Missing(private val time: TimeSource = TimeSource.Monotonic) {
    private val since = ConcurrentHashMap<Any, TimeMark>()

    operator fun plusAssign(what: Any) {
        since.values.removeIf { it.isOld() }
        since[what] = time.markNow()
    }

    operator fun contains(what: Any) = since[what]?.isOld() == false

    private fun TimeMark.isOld() = elapsedNow() >= 1.minutes
}
