package ephyra.tv.signin

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import ephyra.shared.R as Shared
import ephyra.shared.ui.theme.MOVE_DURATION
import ephyra.tv.R

/** How long the app may take to open before the logo shows, in ms. Shown at once, it would only flash */
private const val WAIT = 200

/** The logo while the app opens, when that takes a moment. Android itself shows a TV only a plain colour */
@Composable
fun Opening() {
    val shown = remember { Animatable(0f) }

    LaunchedEffect(shown) { shown.animateTo(1f, tween(MOVE_DURATION.inWholeMilliseconds.toInt(), delayMillis = WAIT)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.drawBehind { glow() }, Alignment.Center) {
        AndroidView(::swimmingLogo)
    }
}

/** Android plays the vector's movement on its own thread, so it goes on while the app is busy */
private fun swimmingLogo(context: Context) = ImageView(context).apply {
    contentDescription = context.getString(Shared.string.app_name)
    val logo = context.getDrawable(R.drawable.opening) as AnimatedVectorDrawable
    logo.registerAnimationCallback(object : Animatable2.AnimationCallback() {
        override fun onAnimationEnd(drawable: Drawable) {
            if (ValueAnimator.areAnimatorsEnabled()) logo.start()
        }
    })
    setImageDrawable(logo)
    logo.start()
}
