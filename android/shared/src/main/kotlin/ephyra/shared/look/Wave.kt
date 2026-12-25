package ephyra.shared.look

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.currentCoroutineContext

/** How much there is to see of a shape at rest */
private const val REST = .34f

/** In ms: from one wave to the next, how long a shape takes to get bright, and how long the wave is on its way to the right edge and to the lower one */
private const val LOOP = 2_400
private const val RISE = 672
private const val ACROSS = 1_000
private const val DOWN = 360

/** The wave of light over the grey shapes of a page that loads. It starts when the page opens */
class Wave {
    private var time by mutableLongStateOf(0)

    /** How much there is to see of a shape now, from 0 to 1. [left] and [top] are its place, as a part of the screen. Read only while drawing */
    fun alpha(left: Float, top: Float) = waveAlpha(time, left, top)

    /** Without animations in Android the shapes stay at rest */
    suspend fun run() {
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return

        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { time = it - start }
    }
}

/** [time] is in ms, since the page opened. A shape is at rest until the first wave comes */
fun waveAlpha(time: Long, left: Float, top: Float): Float {
    val since = time - ACROSS * left - DOWN * top
    if (since <= 0f) return REST

    val here = since % LOOP / RISE // 1 is where it is brightest, and at 2 the wave is gone
    val light = if (here < 1f) here else (2f - here).coerceAtLeast(0f)
    return lerp(REST, 1f, EaseInOut.transform(light))
}

@Composable
fun rememberWave(): Wave {
    val wave = remember { Wave() }
    LaunchedEffect(wave) { wave.run() }
    return wave
}
