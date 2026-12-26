package ephyra.shared.features

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * "Try again", for everything on the screen at once. The parts of a page, and the bar over it, ask the same server, so they
 * have usually failed together
 */
class Retry {
    private val mutableRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val requests: Flow<Unit> = mutableRequests

    fun request() {
        mutableRequests.tryEmit(Unit)
    }
}
