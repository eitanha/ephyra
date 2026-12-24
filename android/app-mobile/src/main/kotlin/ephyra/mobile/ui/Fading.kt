package ephyra.mobile.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import ephyra.shared.look.MOVE

/** From one screen to the next */
val Fading: ContentTransform = fadeIn(tween(MOVE)) togetherWith fadeOut(tween(MOVE))
