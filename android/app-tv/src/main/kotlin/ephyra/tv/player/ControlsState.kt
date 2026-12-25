package ephyra.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.shared.player.IntroSkip
import ephyra.shared.player.PlayerStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val HIDE_AFTER = 5_000L
private const val STEP = 10_000L

/** How often the position on the screen is renewed, in ms */
private const val TICK = 250L

/**
 * The controls over the film: whether they show, and where the film is. While the user seeks, only [seekTo] moves, and the film
 * waits. Whatever makes the film play also takes the controls away, and pausing brings them. [moveTo] gives something the remote.
 */
class ControlsState(
    private val player: Player,
    val lengthMs: () -> Long?,
    private val moveTo: (FocusRequester) -> Unit = { it.requestFocus() },
) {
    val playButton = FocusRequester()
    val bar = FocusRequester()
    val exitButton = FocusRequester()
    val skipButton = FocusRequester()

    var shown by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(player.currentPosition)
        private set

    /** Where the user seeks to, and null while they do not */
    var seekTo by mutableStateOf<Long?>(null)
        private set

    /** Counts the keys, so that each one starts the wait of [hideLater] again */
    private var used by mutableIntStateOf(0)

    /** A menu has the remote. The controls stay for as long */
    var inMenu by mutableStateOf(false)

    /** The episodes or the chapters are open. They take the place of the controls, which come back after them */
    var inList by mutableStateOf(false)

    /** Skip intro has the remote. When it goes, Play gets it */
    var onSkip = false
    private val intro = IntroSkip(player, over = { if (onSkip) moveTo(playButton) })

    /** Not while the user seeks, since the preview is there */
    val offersSkip get() = intro.to != null && !seeking && !inList

    val seeking get() = seekTo != null

    /** Where the mark on the bar is */
    val markMs get() = seekTo ?: positionMs

    /** Brings the controls, with the remote at Play. It stays where it is when they are there already */
    fun show() {
        if (shown) return
        shown = true
        moveTo(playButton)
    }

    /** Goes on from the mark while seeking. Otherwise it pauses or plays */
    fun playOrPause() {
        val to = seekTo
        when {
            to != null -> goOnFrom(to)
            player.playWhenReady -> pause()
            else -> play()
        }
    }

    fun pause() {
        player.pause()
        show()
    }

    /** Plays from the mark while seeking, and otherwise from where the film is */
    fun goOn() = goOnFrom(seekTo)

    fun restart() = goOnFrom(0)

    fun skipIntro() {
        val to = intro.to ?: return
        intro.close()
        goOnFrom(to)
    }

    suspend fun watchIntro(where: Intro) = intro.watch(where)

    /** Closes the list, and plays from there, or on from where the film is */
    fun playFrom(ms: Long?) {
        inList = false
        goOnFrom(ms)
    }

    /** Back only leaves the player when there is nothing to close first */
    val backStays get() = seeking || shown || offersSkip

    /** Ends seeking where the film was, or closes the controls, or then Skip intro. A paused film stays paused */
    fun back() = when {
        seeking -> play()
        shown -> shown = false
        else -> intro.close()
    }

    /** The user has pressed a key, so they still use the controls */
    fun use() {
        used++
    }

    /** Seeks one step on the bar, which gets longer while the key is held. [by] is -1 or 1 */
    fun seek(by: Int, repeat: Int = 0) {
        shown = true
        moveTo(bar)
        val length = lengthMs() ?: return
        val step = STEP * (1 + repeat / 8).coerceAtMost(6)
        if (!seeking) stopHere()
        seekTo = (markMs + by * step).coerceIn(0, length)
    }

    suspend fun watchPosition() {
        while (true) {
            positionMs = player.currentPosition
            delay(TICK)
        }
    }

    /** After a while without a key, unless the film does not [run] or the user is not done */
    suspend fun hideLater(run: () -> Boolean) = snapshotFlow { used to (run() && !seeking && !inMenu && !inList) }.collectLatest { (_, mayHide) ->
        if (!mayHide) return@collectLatest
        delay(HIDE_AFTER)
        shown = false
    }

    /** The position on the screen is only renewed while the controls show, so it can be an old one */
    private fun stopHere() {
        player.pause()
        positionMs = player.currentPosition
    }

    private fun goOnFrom(ms: Long?) {
        if (ms != null) player.seekTo(ms)
        positionMs = player.currentPosition
        play()
    }

    private fun play() {
        seekTo = null
        player.play()
        shown = false
    }
}

@Composable
fun rememberControls(
    player: Player,
    open: Boolean,
    status: PlayerStatus,
    lengthMs: Long?,
    intro: Intro?,
    seekingTo: (Long?) -> Unit,
): ControlsState {
    val latest by rememberUpdatedState(seekingTo)
    val length by rememberUpdatedState(lengthMs)
    val runs by rememberUpdatedState(!status.paused && !status.waiting)
    val controls = remember(player) { ControlsState(player, lengthMs = { length }) }

    LaunchedEffect(controls) { controls.hideLater { runs } }
    LaunchedEffect(controls, open, intro) { if (open && intro != null) controls.watchIntro(intro) }
    LaunchedEffect(controls) { snapshotFlow { controls.seekTo }.collect { latest(it) } }
    LaunchedEffect(controls, controls.shown) { if (controls.shown) controls.watchPosition() }
    return controls
}
