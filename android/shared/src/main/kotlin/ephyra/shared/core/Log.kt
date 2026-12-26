package ephyra.shared.core

import ephyra.core.LogLevel
import ephyra.core.android.log
import ephyra.core.android.startLog
import java.io.File

/** Writes to the core's log, so one log holds the whole app's timeline. [source] is the part of the app a line is from */
object Log {
    private var isDevelopment = false

    /** Starts the log, and adds crashes to it */
    internal fun start(folder: File, isDevelopment: Boolean) {
        this.isDevelopment = isDevelopment
        startLog(folder.path, isDevelopment)

        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, crash ->
            error("crash", "on ${thread.name}: ${crash.stackTraceToString()}")
            usual?.uncaughtException(thread, crash)
        }
    }

    fun error(source: String, message: String) = log(LogLevel.ERROR, source, message)

    fun warn(source: String, message: String) = log(LogLevel.WARN, source, message)

    fun info(source: String, message: String) = log(LogLevel.INFO, source, message)

    /** Only in development builds. The message is not even made in others */
    fun debug(source: String, message: () -> String) {
        if (isDevelopment) log(LogLevel.DEBUG, source, message())
    }
}
