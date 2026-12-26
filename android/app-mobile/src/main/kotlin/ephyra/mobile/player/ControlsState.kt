package ephyra.mobile.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.shared.playback.PlayerStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val HIDE_AFTER = 5_000L

/** How often the position on the screen is renewed, in ms */
private const val TICK = 250L

/** So far into an episode, going back starts it again before it goes to the one before it */
private const val AT_THE_START = 5_000L

/** What the buttons under the bar open */
enum class PlayerPanel { List, Speed, Audio, Subtitles }

/** The controls over the film: whether they show, where the film is, and what the fingers do. While the user seeks, only [seekTo] moves */
class ControlsState(private val player: Player, private val length: () -> Long?) {
    var shown by mutableStateOf(true)
        private set
    var positionMs by mutableLongStateOf(player.currentPosition)
        private set
    val lengthMs get() = length() ?: 0

    /** Where the user seeks to, and null while they do not */
    var seekTo by mutableStateOf<Long?>(null)
        private set
    var speed by mutableFloatStateOf(player.playbackParameters.speed)
        private set

    /** The controls stay for as long as one is open */
    var panel by mutableStateOf<PlayerPanel?>(null)
        private set
    private var used by mutableIntStateOf(0)
    private val intro = IntroSkip(player)

    /** Then the film takes no touches, and the controls are only the button to unlock */
    var locked by mutableStateOf(false)
        private set

    val seeking get() = seekTo != null

    /** Where the mark on the bar is */
    val markMs get() = seekTo ?: positionMs

    val offersSkip get() = intro.to != null && !seeking && !locked

    /** Not while a finger is on the bar, which would go away under it */
    fun showOrHide() {
        if (seeking) return
        used++
        shown = !shown
    }

    /** Before something else shows over the film */
    fun hide() {
        if (!seeking) shown = false
    }

    fun lock() {
        used++
        locked = true
    }

    fun unlock() {
        used++
        locked = false
    }

    /** Whether Back does something here before it leaves the player */
    val backStays get() = panel != null || locked

    /** Closes the panel. A locked player only shows how to unlock it */
    fun back() {
        if (panel != null) return closePanel()
        used++
        shown = true
    }

    fun playOrPause() {
        used++
        if (player.playWhenReady) player.pause() else player.play()
    }

    /** Forward, or back when it is less than nothing */
    fun skip(seconds: Int) = goTo(player.currentPosition + seconds * 1_000L)

    /** To the start of the episode, unless it is there already. Returns whether it did */
    fun startAgain(): Boolean {
        if (player.currentPosition < AT_THE_START) return false
        goTo(0)
        return true
    }

    /** Moves only the mark on the bar, to a [part] of the film from 0 to 1. The controls can be fading out when the finger comes down */
    fun seek(part: Float) {
        val length = length() ?: return
        shown = true
        seekTo = (length * part.coerceIn(0f, 1f)).toLong()
    }

    /** The film goes on from the mark */
    fun endSeeking() {
        seekTo?.let(::goTo)
        seekTo = null
    }

    /** The film stays where it is */
    fun stopSeeking() {
        seekTo = null
    }

    fun skipIntro() {
        val to = intro.to ?: return
        intro.close()
        goTo(to)
    }

    fun playAt(speed: Float) {
        this.speed = speed
        player.setPlaybackSpeed(speed)
    }

    fun open(panel: PlayerPanel) {
        this.panel = panel
    }

    fun closePanel() {
        used++
        panel = null
    }

    /** Closes the list, and plays from there, or on from where the film is */
    fun playFrom(ms: Long?) {
        closePanel()
        ms?.let(::goTo)
        player.play()
    }

    suspend fun watchIntro(where: Intro) = intro.watch(where)

    suspend fun watchPosition() {
        while (true) {
            positionMs = player.currentPosition
            delay(TICK)
        }
    }

    /** After a while without a finger, unless the film does not [run] or the user is not done */
    suspend fun hideLater(run: () -> Boolean) = snapshotFlow { used to (run() && !seeking && panel == null) }.collectLatest { (_, mayHide) ->
        if (!mayHide) return@collectLatest
        delay(HIDE_AFTER)
        shown = false
    }

    private fun goTo(ms: Long) {
        used++
        player.seekTo(ms.coerceIn(0, length() ?: Long.MAX_VALUE))
        positionMs = player.currentPosition
    }
}

/** Until the film is [open] the player is at 0, and not where the film starts */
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
    val runs by rememberUpdatedState(open && !status.isPaused && !status.isBuffering)
    val controls = remember(player) { ControlsState(player) { length } }

    LaunchedEffect(controls) { controls.hideLater { runs } }
    LaunchedEffect(controls, open, intro) { if (open && intro != null) controls.watchIntro(intro) }
    LaunchedEffect(controls) { snapshotFlow { controls.seekTo }.collect { latest(it) } }
    LaunchedEffect(controls, open) { if (open) controls.watchPosition() }
    return controls
}
