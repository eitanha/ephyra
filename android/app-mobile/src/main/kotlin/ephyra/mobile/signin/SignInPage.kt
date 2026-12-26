package ephyra.mobile.signin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.mobile.components.IconButton
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.drawGlow
import ephyra.shared.ui.theme.Colors

private val TopHeight = 52.dp

/**
 * What every page before sign-in has: the logo at the top beside the way [back], and its [content] in the middle. It scrolls when the
 * keyboard leaves too little room for it. On a phone its [buttons] are at the bottom, near the thumb.
 */
@Composable
fun SignInPage(back: (() -> Unit)?, buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val wide = isWide()

    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawGlow(if (wide) .34f else .7f, .42f) }.safeDrawingPadding()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).fillMaxWidth().padding(20.dp, 12.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterHorizontally,
        ) {
            Top(back)
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(vertical = 28.dp)) {
                content()
                if (wide) Buttons(Modifier.padding(top = 28.dp), buttons)
            }
            if (wide) Box(Modifier.height(TopHeight)) else Buttons(Modifier, buttons) // As high as the top, so the middle is the middle
        }
    }
}

@Composable
private fun Top(back: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth().height(TopHeight), Alignment.TopCenter) {
        Image(
            painterResource(Shared.drawable.logo),
            stringResource(Shared.string.app_name),
            Modifier.padding(top = 9.dp).size(121.dp, 25.6.dp),
        )
        if (back != null) {
            IconButton(
                Shared.drawable.ic_back,
                stringResource(Shared.string.back),
                back,
                Modifier.align(Alignment.TopStart).offset(x = (-8).dp).background(Colors.Scrim, CircleShape),
            )
        }
    }
}

@Composable
private fun Buttons(modifier: Modifier, buttons: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), content = buttons)
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Label(text, TextStyles.PageTitle, Colors.Text, modifier = modifier.semantics { heading() })
