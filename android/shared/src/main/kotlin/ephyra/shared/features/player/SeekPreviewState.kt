package ephyra.shared.features.player

import ephyra.core.MediaVersion
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn

/**
 * Where the user seeks to in the [version] that plays, and the picture of that moment. [awaitPlayback] waits until the film plays and says
 * where it is, so that the download of the pictures does not make it start later
 */
class SeekPreviewState(
    private val loader: SeekPreviewLoader,
    version: Flow<MediaVersion>,
    scope: CoroutineScope,
    private val awaitPlayback: suspend () -> Duration,
) {
    /** Null while the user does not seek */
    private val position = MutableStateFlow<Duration?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val preview = version.distinctUntilChangedBy { it.previews } // Its default tracks can change while it plays
        .flatMapLatest { merge(loader.preview(it, position), downloadSheets(it)) }
        .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    /** Null when the user stops seeking */
    fun updatePosition(position: Duration?) {
        this.position.value = position
    }

    private fun downloadSheets(version: MediaVersion): Flow<Nothing> = flow { loader.downloadSheets(version, awaitPlayback()) }
}
