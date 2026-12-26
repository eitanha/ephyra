package ephyra.shared.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlin.time.Duration.Companion.milliseconds

/** How long everything takes to move, and how. The design has the same for all of it */
val MOVE_DURATION = 220.milliseconds
val MOVE_EASING = CubicBezierEasing(.2f, 0f, 0f, 1f)

private val FADE_DURATION = 300.milliseconds

fun <T> moveSpec(easing: Easing = MOVE_EASING): FiniteAnimationSpec<T> = tween(MOVE_DURATION.inWholeMilliseconds.toInt(), easing = easing)

/** For what comes and goes in its place. [MOVE_EASING] is so quick at its start that a fade looks like a jump */
fun fadeSpec(): FiniteAnimationSpec<Float> = tween(FADE_DURATION.inWholeMilliseconds.toInt(), easing = LinearEasing)
