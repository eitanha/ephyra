package ephyra.tv.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith

/** From one screen to the next. An animation would draw two full pages in every frame */
val NoMovement = EnterTransition.None togetherWith ExitTransition.None
