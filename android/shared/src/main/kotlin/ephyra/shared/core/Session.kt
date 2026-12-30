package ephyra.shared.core

import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.core.CoreSessionInterface
import ephyra.core.Intro
import ephyra.core.ItemId
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackSelection
import ephyra.core.PlayerBackend
import ephyra.core.PreviewSheet
import ephyra.core.VideoPreviews
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The open account, and what belongs to it */
class Session(
    private val core: CoreSessionInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val library = Library(core.library(), dispatcher)
    val marks = Marks(core.marks(), dispatcher)
    val trackMemory = TrackMemory(core.trackMemory(), dispatcher)

    /** The account as this device knows it, then as the server has it */
    fun account(): Flow<Account> = flow {
        emit(core.savedAccount())
        emit(core.account())
    }.distinctUntilChanged().flowOn(dispatcher)

    /** Where the intro of a file is, when the server has marked it. Asked once, since it does not change while the file plays */
    @Throws(CoreException::class)
    suspend fun intro(versionId: String): Intro? = withContext(dispatcher) { core.intro(versionId) }

    /** Where to download a sheet of previews. The first [index] is 0 */
    suspend fun previewSheet(previews: VideoPreviews, index: Int): PreviewSheet =
        withContext(dispatcher) { core.previewSheet(previews, index.toUInt()) }

    /**
     * Plays an item, and returns at its end. Cancelling it stops the player, and the server is still told where. While it
     * plays, it changes to each of the [selections].
     */
    @Throws(CoreException::class)
    suspend fun play(itemId: ItemId, player: PlayerBackend, config: PlaybackConfig, selections: Flow<PlaybackSelection>) =
        withContext(dispatcher) {
            core.play(itemId, player, config).use { playback ->
                val selecting = launch { selections.collect(playback::select) }
                playback.waitUntilFinished()
                selecting.cancel()
            }
        }
}
