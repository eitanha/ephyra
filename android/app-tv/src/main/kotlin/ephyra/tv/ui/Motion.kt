package ephyra.tv.ui

import android.os.Trace
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.util.lerp
import ephyra.shared.ui.theme.MOVE_DURATION
import ephyra.shared.ui.theme.MOVE_EASING
import ephyra.shared.ui.theme.moveSpec
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** At 60 Hz. At another rate, only the first frame of a movement is a little off */
private const val FRAME = 16_666_667L

/**
 * Moves something to a [place] in pixels. One loop runs as long as it moves. A new place only changes where the loop goes: starting
 * a new animation for every key would cost a frame without movement each time, and that is visible while a key is held.
 *
 * [name] is what the place is called in a recording, to measure how even the movement is.
 */
class Motion(private val name: String, private val scope: CoroutineScope, private val remote: Remote) {
    private class Plan(
        val slide: TargetBasedAnimation<Float, AnimationVector1D>,
        val length: Long,
        val each: (Float) -> Unit,
        val then: () -> Unit,
    )

    var place by mutableIntStateOf(0)
        private set

    private var plan: Plan? = null
    private var began = 0L
    private var lastFrame = 0L
    private var running = false
    private var speed = 0f

    val isMoving get() = plan != null

    /** Android's animations are turned off */
    private val still get() = scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f

    /** Goes there at once */
    fun jump(to: Int) {
        plan = null
        speed = 0f
        place = to
    }

    /**
     * Moves there in the way that fits what the remote does, which is the same for everything that moves. [step] is what one press
     * moves by, and [further] says that a held key would go on after [to].
     *
     * [each] gets how far along the change of the cards is, on every frame, from 0 to 1. It takes [MOVE_DURATION], also when the place
     * is reached earlier. [then] runs on arrival.
     */
    fun go(to: Int, step: Int, further: Boolean, each: ((Float) -> Unit)? = null, then: () -> Unit = {}) {
        if (still) {
            jump(to)
            each?.invoke(1f)
            return then()
        }
        val slide = TargetBasedAnimation(way(to, step, further), Float.VectorConverter, place.toFloat(), to.toFloat(), speed)
        val length = if (each == null) slide.durationNanos else maxOf(slide.durationNanos, MOVE_DURATION.inWholeNanoseconds)

        plan = Plan(slide, length, each ?: {}, then)
        began = lastFrame
        if (!running) scope.launch { loop() }
    }

    private suspend fun loop() {
        if (running) return
        running = true
        try {
            withFrameNanos { now ->
                began = now - FRAME // Moves on the very first frame
                frame(now)
            }
            while (plan != null) withFrameNanos(::frame)
        } finally {
            running = false
            jump(place)
        }
    }

    /** Runs inside withFrameNanos. After it, the change would only show in the next frame */
    private fun frame(now: Long) {
        val plan = plan ?: return
        val time = now - began
        lastFrame = now

        place = plan.slide.getValueFromNanos(time).roundToInt()
        speed = plan.slide.getVelocityVectorFromNanos(time).value
        Trace.setCounter(name, place.toLong())
        plan.each(MOVE_EASING.transform((time / MOVE_DURATION.inWholeNanoseconds.toFloat()).coerceIn(0f, 1f)))

        if (time < plan.length) return
        this.plan = null
        speed = 0f
        plan.then()
    }

    private fun way(to: Int, step: Int, further: Boolean) = when {
        remote.held && further && to != place -> steady(to, step)
        remote.held || isMoving && to != place -> slowDown(to)
        else -> once()
    }

    /** For a single press */
    private fun once(): FiniteAnimationSpec<Float> = moveSpec()

    /**
     * For a held key: one [step] for every repeat, at an even speed. It hardly changes when a repeat comes a frame early or late,
     * because the list stays about one step behind. It starts slower to get that far behind.
     */
    private fun steady(to: Int, step: Int): FiniteAnimationSpec<Float> {
        val steps = abs(to - place) / step.toFloat()
        val pace = when {
            steps < 1.5f -> lerp(.6f, .96f, (steps - 1f).coerceAtLeast(0f) * 2)
            else -> (.96f + (steps - 1.5f) * .1f).coerceAtMost(1.2f)
        }
        return tween((steps * remote.repeat / pace).roundToInt().coerceAtLeast(1), easing = LinearEasing)
    }

    /** For when the key is let go, or comes again on the way: goes on at the current speed and slows down, without going past [to] */
    private fun slowDown(to: Int): FiniteAnimationSpec<Float> {
        val fastest = abs(speed) / abs(to - place).coerceAtLeast(1)
        val rate = maxOf(sqrt(Spring.StiffnessMedium), fastest).coerceAtMost(200f)
        return spring(stiffness = rate * rate)
    }
}
