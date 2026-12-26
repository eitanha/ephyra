package ephyra.mobile.player

import android.media.AudioManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private const val HOLD_SPEED = 1.5f

/** How long the page shows what two taps have skipped. Until then one more tap skips again */
private val SHOW_SKIP = 400.milliseconds

/** A drag from here may be meant for Android, which has its bars there */
private val AndroidsEdge = 32.dp

/** The sides of the film. One finger moves the brightness at the left and the volume at the right, and two taps skip back or forward */
enum class Side { Left, Right }

/** The level the user moves, and where it is, from 0 to 1 */
data class MovedLevel(val side: Side, val part: Float)

/** Spreads over a [side] of the film from where a tap was, [at] that place. Two taps at the same place are not equal, so each has its own */
class SkipRipple(val side: Side, val at: Offset)

/** What the fingers do on the film itself. Each gesture sends the controls away */
class Gestures(private val player: Player, private val controls: ControlsState, private val levels: Map<Side, Level>) {
    var level by mutableStateOf<MovedLevel?>(null)
        private set

    /** How much was skipped, and less than nothing for back. Null when that is over */
    var skipped by mutableStateOf<Duration?>(null)
        private set

    /** Of the last tap that skipped. It leaves together with what [skipped] shows */
    var ripple by mutableStateOf<SkipRipple?>(null)
        private set

    /** Set while a finger holds the film */
    var fastSpeed by mutableStateOf<Float?>(null)
        private set

    /** Whether a finger is on the film, other than to move a level */
    var touched by mutableStateOf(false)
        private set

    fun startLevel(side: Side) {
        controls.hide()
        level = MovedLevel(side, levels.getValue(side).part)
    }

    /** Moves the level [by] a part of all it has */
    fun moveLevel(by: Float) {
        val now = level ?: return
        val part = (now.part + by).coerceIn(0f, 1f)
        level = now.copy(part = part)
        levels.getValue(now.side).part = part
    }

    fun endLevel() {
        level = null
    }

    /** More skips in one direction are counted together. The tap was [at] this place of the film */
    fun skip(side: Side, at: Offset, interval: Duration) {
        val by = if (side == Side.Left) -interval else interval
        val before = skipped?.takeIf { it.isPositive() == by.isPositive() } ?: Duration.ZERO
        controls.hide()
        controls.skip(by)
        skipped = before + by
        ripple = SkipRipple(side, at)
    }

    fun endSkip() {
        skipped = null
        ripple = null
    }

    fun touch() {
        touched = true
    }

    /** Never slower than the user has chosen */
    fun hold() {
        if (!player.isPlaying) return
        controls.hide()
        fastSpeed = maxOf(HOLD_SPEED, controls.speed).also(player::setPlaybackSpeed)
    }

    /** The finger is gone, and with it what holding did */
    fun release() {
        touched = false
        if (fastSpeed == null) return
        fastSpeed = null
        player.setPlaybackSpeed(controls.speed)
    }
}

/** A tap brings and hides the [controls]. All else waits until the film is [open], and stops while the screen is locked */
fun Modifier.gestures(controls: ControlsState, gestures: Gestures, open: Boolean, skipInterval: Duration): Modifier {
    if (!open || controls.locked) return pointerInput(controls) { detectTapGestures { controls.showOrHide() } }
    return pointerInput(gestures) { drags(gestures) }.pointerInput(controls, gestures, skipInterval, gestures.skipped != null) { taps(controls, gestures, skipInterval) }
}

/** Where the finger comes down counts, since a fast one is far from the edge when it becomes a drag */
private suspend fun PointerInputScope.drags(gestures: Gestures) = detectDragGestures(
    Orientation.Vertical,
    onDragStart = { down, _, _ -> if (!isAtEdge(down.position)) gestures.startLevel(side(down.position)) },
    onDragEnd = { gestures.endLevel() },
    onDragCancel = gestures::endLevel,
) { _, by -> gestures.moveLevel(-by.y / size.height) }

/** After two taps, each further one skips at once and does not wait for a second */
private suspend fun PointerInputScope.taps(controls: ControlsState, gestures: Gestures, skipInterval: Duration) {
    val skip = { at: Offset -> gestures.skip(side(at), at, skipInterval) }
    val skips = gestures.skipped != null

    detectTapGestures(
        onDoubleTap = skip.takeUnless { skips },
        onLongPress = { gestures.hold() },
        onPress = {
            gestures.touch()
            try {
                awaitRelease()
            } finally {
                gestures.release()
            }
        },
        onTap = if (skips) skip else { _ -> controls.showOrHide() },
    )
}

private fun PointerInputScope.isAtEdge(at: Offset) = at.y !in AndroidsEdge.toPx()..size.height - AndroidsEdge.toPx()

private fun PointerInputScope.side(at: Offset) = if (at.x < size.width / 2) Side.Left else Side.Right

@Composable
fun rememberGestures(player: Player, controls: ControlsState): Gestures {
    val activity = checkNotNull(LocalActivity.current)
    val gestures = remember(player, controls, activity) {
        val levels = mapOf(
            Side.Left to Brightness(activity),
            Side.Right to Volume(activity.getSystemService(AudioManager::class.java)),
        )
        Gestures(player, controls, levels)
    }

    LaunchedEffect(gestures, gestures.skipped, gestures.touched) {
        if (gestures.skipped == null || gestures.touched) return@LaunchedEffect // The taps start anew then, and would forget the finger
        delay(SHOW_SKIP)
        gestures.endSkip()
    }
    return gestures
}
