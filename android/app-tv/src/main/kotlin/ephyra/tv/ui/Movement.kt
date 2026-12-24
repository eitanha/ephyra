package ephyra.tv.ui

import androidx.compose.animation.core.CubicBezierEasing

/** How long everything takes to move, in ms, and how. The design has the same for all of it */
const val MOVE = 220
val Move = CubicBezierEasing(.2f, 0f, 0f, 1f)
