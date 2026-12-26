package ephyra.shared.core

import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.core.CoreSessionInterface
import ephyra.core.ItemId
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackSelection
import ephyra.core.PlayerBackend
import ephyra.core.VideoPreviews
import ephyra.shared.pictures.Download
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
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    val library = Library(core.library(), background)
    val retry = Retry()

    /** The account as this device knows it, then as the server has it */
    fun account(): Flow<Account> = flow {
        emit(core.savedAccount())
        emit(core.account())
    }.distinctUntilChanged().flowOn(background)

    /** Where to download a sheet of previews. The first is 0 */
    suspend fun sheet(of: VideoPreviews, number: Int): Download = withContext(background) {
        core.previewSheet(of, number.toUInt()).let { Download(it.url, it.headers) }
    }

    /**
     * Plays an item, and returns at its end. Cancelling it stops the player, and the server is still told where. While it
     * plays, it changes to everything that is [selected].
     */
    @Throws(CoreException::class)
    suspend fun play(item: ItemId, player: PlayerBackend, config: PlaybackConfig, selected: Flow<PlaybackSelection>) =
        withContext(background) {
            core.play(item, player, config).use { playback ->
                val selecting = launch { selected.collect(playback::select) }
                playback.waitUntilFinished()
                selecting.cancel()
            }
        }
}
