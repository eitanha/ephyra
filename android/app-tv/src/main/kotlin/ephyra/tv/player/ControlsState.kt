package ephyra.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.playback.position
import ephyra.shared.playback.seekTo
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val HIDE_AFTER = 5.seconds
private val STEP = 10.seconds

/** How often the position on the screen is renewed */
private val TICK = 250.milliseconds

/**
 * The controls over the film: whether they show, and where the film is. While the user seeks, only [seekTo] moves, and the film
 * waits. Whatever makes the film play also takes the controls away, and pausing brings them. [moveTo] gives something the remote.
 */
class ControlsState(
    private val player: Player,
    val length: () -> Duration?,
    private val moveTo: (FocusRequester) -> Unit = { it.requestFocus() },
) {
    val playButton = FocusRequester()
    val bar = FocusRequester()
    val exitButton = FocusRequester()
    val skipButton = FocusRequester()

    var shown by mutableStateOf(false)
        private set
    var position by mutableStateOf(player.position)
        private set

    /** Where the user seeks to, and null while they do not */
    var seekTo by mutableStateOf<Duration?>(null)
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
    val markPosition get() = seekTo ?: position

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

    fun restart() = goOnFrom(Duration.ZERO)

    fun skipIntro() {
        val to = intro.to ?: return
        intro.close()
        goOnFrom(to)
    }

    suspend fun watchIntro(where: Intro) = intro.watch(where)

    /** Closes the list, and plays from there, or on from where the film is */
    fun playFrom(position: Duration?) {
        inList = false
        goOnFrom(position)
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
        val length = length() ?: return
        val step = STEP * (1 + repeat / 8).coerceAtMost(6)
        if (!seeking) stopHere()
        seekTo = (markPosition + step * by).coerceIn(Duration.ZERO, length)
    }

    suspend fun watchPosition() {
        while (true) {
            position = player.position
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
        position = player.position
    }

    private fun goOnFrom(start: Duration?) {
        if (start != null) player.seekTo(start)
        position = player.position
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
    length: Duration?,
    intro: Intro?,
    seekingTo: (Duration?) -> Unit,
): ControlsState {
    val latest by rememberUpdatedState(seekingTo)
    val latestLength by rememberUpdatedState(length)
    val runs by rememberUpdatedState(!status.isPaused && !status.isBuffering)
    val controls = remember(player) { ControlsState(player, length = { latestLength }) }

    LaunchedEffect(controls) { controls.hideLater { runs } }
    LaunchedEffect(controls, open, intro) { if (open && intro != null) controls.watchIntro(intro) }
    LaunchedEffect(controls) { snapshotFlow { controls.seekTo }.collect { latest(it) } }
    LaunchedEffect(controls, controls.shown) { if (controls.shown) controls.watchPosition() }
    return controls
}
