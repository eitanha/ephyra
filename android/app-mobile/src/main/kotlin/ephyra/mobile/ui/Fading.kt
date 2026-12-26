package ephyra.mobile.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import ephyra.shared.ui.theme.moveSpec

/** From one screen to the next */
val Fading: ContentTransform = fadeIn(moveSpec(FastOutSlowInEasing)) togetherWith fadeOut(moveSpec(FastOutSlowInEasing))
