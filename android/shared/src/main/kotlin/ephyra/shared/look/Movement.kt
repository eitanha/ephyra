package ephyra.shared.look

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween

/** How long everything takes to move, in ms, and how. The design has the same for all of it */
const val MOVE = 220
val Move = CubicBezierEasing(.2f, 0f, 0f, 1f)

/** For what comes and goes in its place. [Move] is so quick at its start that a fade looks like a jump */
fun fade(): FiniteAnimationSpec<Float> = tween(FADE, easing = LinearEasing)

private const val FADE = 300
