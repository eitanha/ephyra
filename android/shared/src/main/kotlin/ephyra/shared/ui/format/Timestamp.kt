package ephyra.shared.ui.format

/** A time in a film, such as "30:40", or "1:02:03" once it has hours */
fun formatTimestamp(ms: Long, withHours: Boolean = false): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val rest = "%02d".format(seconds % 60)
    val minutes = seconds / 60 % 60
    return if (hours > 0 || withHours) "$hours:%02d:$rest".format(minutes) else "$minutes:$rest"
}
