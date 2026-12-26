package ephyra.shared.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.util.lerp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.currentCoroutineContext

/** How much there is to see of a shape at rest */
private const val REST_ALPHA = .34f

/** From one wave to the next, and how long a shape takes to get bright */
private val WAVE_INTERVAL = 2400.milliseconds
private val RISE_DURATION = 672.milliseconds

/** How long a wave is on its way to the right edge, and to the lower one */
private val HORIZONTAL_DELAY = 1000.milliseconds
private val VERTICAL_DELAY = 360.milliseconds

/** The wave of light over the grey shapes of a page that loads. It starts when the page opens */
class ShimmerState {
    private var elapsed by mutableStateOf(Duration.ZERO)

    /** How much there is to see of a shape now, from 0 to 1. [left] and [top] are its place, as a part of the screen. Read only while drawing */
    fun alpha(left: Float, top: Float) = shimmerAlpha(elapsed, left, top)

    /** Without animations in Android the shapes stay at rest */
    suspend fun run() {
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return

        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { elapsed = (it - start).milliseconds }
    }
}

/** When the page has been open for the [elapsed] time. A shape is at rest until the first wave comes */
fun shimmerAlpha(elapsed: Duration, left: Float, top: Float): Float {
    val sinceFirstWave = elapsed - HORIZONTAL_DELAY * left.toDouble() - VERTICAL_DELAY * top.toDouble()
    if (!sinceFirstWave.isPositive()) return REST_ALPHA

    val phase = (sinceFirstWave / WAVE_INTERVAL % 1 * (WAVE_INTERVAL / RISE_DURATION)).toFloat() // 1 is where it is brightest, and at 2 the wave is gone
    val brightness = if (phase < 1f) phase else (2f - phase).coerceAtLeast(0f)
    return lerp(REST_ALPHA, 1f, EaseInOut.transform(brightness))
}

@Composable
fun rememberShimmerState(): ShimmerState {
    val state = remember { ShimmerState() }
    LaunchedEffect(state) { state.run() }
    return state
}
