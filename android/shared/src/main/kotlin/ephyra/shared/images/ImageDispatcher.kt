package ephyra.shared.images

import android.os.Process
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher

/**
 * Where pictures are decoded and texts are measured. Two threads with a low priority: on all the cores, this work took them
 * away from the threads that put the movement on the screen.
 */
val IMAGE_DISPATCHER: CoroutineDispatcher = Executors.newFixedThreadPool(2) { work ->
    Thread({
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        work.run()
    }, "pictures")
}.asCoroutineDispatcher()
