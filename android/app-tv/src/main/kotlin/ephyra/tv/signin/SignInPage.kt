package ephyra.tv.signin

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.tv.R
import ephyra.tv.ui.aboveKeyboard

/** What every page before sign-in has: the logo at the top, and its [content] in the middle */
@Composable
fun SignInPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().aboveKeyboard(), Alignment.Center) {
        Image(painterResource(R.drawable.logo), stringResource(Shared.string.app_name), Modifier.align(Alignment.TopCenter).padding(top = 28.dp))
        content()
    }
}

/** A light oval in the middle of the page */
fun DrawScope.glow() {
    val (wide, high) = size.width * .34f to size.height * .42f
    val colors = arrayOf(0f to Colors.Glow, .5f to Colors.GlowEdge, 1f to Colors.Ground)

    scale(scaleX = wide / high, scaleY = 1f) {
        drawRect(Brush.radialGradient(*colors, radius = high))
    }
}
