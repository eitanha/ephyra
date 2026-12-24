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
import ephyra.core.Intro
import ephyra.shared.player.PlayerStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val HIDE_AFTER = 5_000L
private const val STEP = 10_000L

/** How often the position on the screen is renewed, in ms */
private const val TICK = 250L

/**
 * The controls over the film: whether they show, where the film is, and what the keys of the remote do. While the user seeks, only
 * [seekTo] moves, and the film waits. Whatever makes the film play also takes the controls away, and pausing brings them.
 */
class ControlsState(private val player: Player, val lengthMs: () -> Long?) {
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
    private var used by mutableIntStateOf(0)

    /** A menu has the remote. The controls stay for as long */
    var inMenu by mutableStateOf(false)

    /** The episodes or the chapters are open. They take the place of the controls, which come back after them */
    var inList by mutableStateOf(false)

    /** Skip intro has the remote. When it goes, Play gets it */
    var onSkip = false
    private val intro = IntroSkip(player, over = { if (onSkip) playButton.requestFocus() })

    /** Not while the user seeks, since the preview is there */
    val offersSkip get() = intro.to != null && !seeking && !inList

    val seeking get() = seekTo != null

    /** Where the mark on the bar is */
    val markMs get() = seekTo ?: positionMs

    /** Goes on from the mark while seeking. Otherwise it pauses or plays */
    fun playOrPause() {
        val to = seekTo
        when {
            to != null -> goOnFrom(to)
            player.playWhenReady -> pause()
            else -> play()
        }
    }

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

    /** Every key comes here before what has the focus gets it. Returns whether it ends here */
    fun key(event: KeyEvent, next: (() -> Unit)?): Boolean {
        if (event.type == KeyEventType.KeyDown) used++
        return when {
            event.isOk && event.held -> true // Otherwise Play, which has the focus by then, gets the rest of the press that paused
            mediaKey(event, next) -> true
            event.type != KeyEventType.KeyDown || event.key == Key.Back || shown -> false
            else -> firstKey(event)
        }
    }

    /** Seeks one step, which gets longer while the key is held. [by] is -1 or 1 */
    fun seek(by: Int, repeat: Int) {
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

    /** What a key does without the controls. Keys that are not for the player go on to the system */
    private fun firstKey(event: KeyEvent): Boolean {
        when {
            event.isOk -> if (offersSkip) skipIntro() else playOrPause()
            event.key == Key.DirectionLeft -> startSeeking(-1)
            event.key == Key.DirectionRight -> startSeeking(1)
            event.key == Key.DirectionUp || event.key == Key.DirectionDown -> show(playButton)
            else -> return false
        }
        return true
    }

    /** The keys that say what they do, wherever the remote is */
    private fun mediaKey(event: KeyEvent, next: (() -> Unit)?): Boolean {
        val press: () -> Unit = when (event.key) {
            Key.MediaPlayPause -> { { if (!event.held) playOrPause() } }
            Key.MediaPlay -> { { goOnFrom(seekTo) } }
            Key.MediaPause -> ::pause
            Key.MediaRewind -> { { startSeeking(-1, event.nativeKeyEvent.repeatCount) } }
            Key.MediaFastForward -> { { startSeeking(1, event.nativeKeyEvent.repeatCount) } }
            Key.MediaNext -> next ?: return false
            else -> return false
        }
        if (event.type == KeyEventType.KeyDown) press()
        return true
    }

    private fun startSeeking(by: Int, repeat: Int = 0) {
        show(bar)
        bar.requestFocus()
        seek(by, repeat)
    }

    /** Brings the controls, with the remote at [start]. It stays where it is when they are there already */
    private fun show(start: FocusRequester) {
        if (shown) return
        shown = true
        start.requestFocus()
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

    private fun pause() {
        player.pause()
        show(playButton)
    }
}

/** All keys that press a button, as Compose sees it. A keyboard has several */
private val KeyEvent.isOk get() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter || key == Key.Spacebar

/** Sent again while the key is down */
private val KeyEvent.held get() = nativeKeyEvent.repeatCount > 0

@Composable
fun rememberControls(player: Player, status: PlayerStatus, lengthMs: Long?, intro: Intro?, seekingTo: (Long?) -> Unit): ControlsState {
    val latest by rememberUpdatedState(seekingTo)
    val length by rememberUpdatedState(lengthMs)
    val runs by rememberUpdatedState(!status.paused && !status.waiting)
    val controls = remember(player) { ControlsState(player) { length } }

    LaunchedEffect(controls) { controls.hideLater { runs } }
    LaunchedEffect(controls, intro) { if (intro != null) controls.watchIntro(intro) }
    LaunchedEffect(controls) { snapshotFlow { controls.seekTo }.collect { latest(it) } }
    LaunchedEffect(controls, controls.shown) { if (controls.shown) controls.watchPosition() }
    return controls
}
