package ephyra.shared.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * "Try again", for everything on the screen at once. The parts of a page, and the bar over it, ask the same server, so they
 * have usually failed together
 */
class Retry {
    private val presses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val pressed: Flow<Unit> = presses

    fun press() {
        presses.tryEmit(Unit)
    }
}
