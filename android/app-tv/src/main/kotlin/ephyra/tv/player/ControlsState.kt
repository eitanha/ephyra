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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import ephyra.shared.player.PlayerStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val HIDE_AFTER = 5_000L
private const val STEP = 10_000L

/** How often the position on the screen is renewed, in ms */
private const val TICK = 250L

/**
 * The controls over the film: whether they show, where the film is, and what the keys of the remote do. While the user seeks, only
 * [seekTo] moves, and the film waits. Whatever makes the film play also takes the controls away, and pausing does not bring them.
 */
class ControlsState(private val player: Player, private val lengthMs: () -> Long?) {
    val playButton = FocusRequester()
    val bar = FocusRequester()

    var shown by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(player.currentPosition)
        private set

    /** Where the user seeks to, and null while they do not */
    var seekTo by mutableStateOf<Long?>(null)
        private set
    private var used by mutableIntStateOf(0)

    /** A menu has the remote. The controls stay for as long */
    var inMenu by mutableStateOf(false)

    val seeking get() = seekTo != null

    /** Where the mark on the bar is */
    val markMs get() = seekTo ?: positionMs

    /** Goes on from the mark while seeking. Otherwise it pauses or plays */
    fun playOrPause() {
        val to = seekTo
        when {
            to != null -> goOnFrom(to)
            player.playWhenReady -> player.pause()
            else -> play()
        }
    }

    fun restart() = goOnFrom(0)

    /** Back only leaves the player when there is nothing to close first */
    val backStays get() = seeking || shown

    /** Ends seeking where the film was, or closes the controls. A paused film stays paused */
    fun back() = if (seeking) play() else shown = false

    /** Every key comes here before what has the focus gets it. Returns whether it ends here */
    fun key(event: KeyEvent, next: (() -> Unit)?): Boolean {
        if (event.type == KeyEventType.KeyDown) used++
        return when {
            mediaKey(event, next) -> true
            event.type != KeyEventType.KeyDown || event.key == Key.Back || shown -> false
            else -> firstKey(event)
        }
    }

    /** Seeks one step, which gets longer while the key is held. [by] is -1 or 1 */
    fun seek(by: Int, repeat: Int) {
        val length = lengthMs() ?: return
        val step = STEP * (1 + repeat / 8).coerceAtMost(6)
        if (!seeking) player.pause()
        seekTo = (markMs + by * step).coerceIn(0, length)
    }

    suspend fun watchPosition() {
        while (true) {
            positionMs = player.currentPosition
            delay(TICK)
        }
    }

    /** After a while without a key, unless the film does not [run] or the user is not done */
    suspend fun hideLater(run: () -> Boolean) = snapshotFlow { used to (run() && !seeking && !inMenu) }.collectLatest { (_, mayHide) ->
        if (!mayHide) return@collectLatest
        delay(HIDE_AFTER)
        shown = false
    }

    /** What a key does without the controls. OK only pauses or plays, and all others bring them back */
    private fun firstKey(event: KeyEvent): Boolean {
        when (event.key) {
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (!event.held) playOrPause()
            Key.DirectionLeft -> startSeeking(-1)
            Key.DirectionRight -> startSeeking(1)
            else -> show()
        }
        return true
    }

    /** The keys that say what they do, wherever the remote is */
    private fun mediaKey(event: KeyEvent, next: (() -> Unit)?): Boolean {
        val press: () -> Unit = when (event.key) {
            Key.MediaPlayPause -> { { if (!event.held) playOrPause() } }
            Key.MediaPlay -> { { goOnFrom(seekTo) } }
            Key.MediaPause -> player::pause
            Key.MediaRewind -> { { startSeeking(-1, event.nativeKeyEvent.repeatCount) } }
            Key.MediaFastForward -> { { startSeeking(1, event.nativeKeyEvent.repeatCount) } }
            Key.MediaNext -> next ?: return false
            else -> return false
        }
        if (event.type == KeyEventType.KeyDown) press()
        return true
    }

    private fun startSeeking(by: Int, repeat: Int = 0) {
        show()
        bar.requestFocus()
        seek(by, repeat)
    }

    /** The remote starts at Play each time */
    private fun show() {
        if (shown) return
        shown = true
        playButton.requestFocus()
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

/** Sent again while the key is down. Otherwise a long press would pause and play in turns */
private val KeyEvent.held get() = nativeKeyEvent.repeatCount > 0

@Composable
fun rememberControls(player: Player, status: PlayerStatus, lengthMs: Long?, seekingTo: (Long?) -> Unit): ControlsState {
    val latest by rememberUpdatedState(seekingTo)
    val length by rememberUpdatedState(lengthMs)
    val runs by rememberUpdatedState(!status.paused && !status.waiting)
    val controls = remember(player) { ControlsState(player) { length } }

    LaunchedEffect(controls) { controls.hideLater { runs } }
    LaunchedEffect(controls) { snapshotFlow { controls.seekTo }.collect { latest(it) } }
    LaunchedEffect(controls, controls.shown) { if (controls.shown) controls.watchPosition() }
    return controls
}
