package ephyra.shared.ui.format

import kotlin.time.Duration

/** A [position] in a film, such as "30:40", or "1:02:03" once it has hours */
fun formatTimestamp(position: Duration, withHours: Boolean = false): String = position.toComponents { hours, minutes, seconds, _ ->
    if (hours > 0 || withHours) "$hours:%02d:%02d".format(minutes, seconds) else "$minutes:%02d".format(seconds)
}
