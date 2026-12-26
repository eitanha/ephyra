package ephyra.mobile.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.GlassButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.QuickConnectState
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.Spinner
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import kotlin.time.Duration

/** How many digits a code has, to draw their places before it is here */
private const val DIGITS = 6

/** Signing in with a code */
@Composable
fun QuickConnect(state: QuickConnectState, server: @Composable () -> Unit, usePassword: () -> Unit) {
    val instead = stringResource(R.string.quick_connect_password)

    SignInPage(back = usePassword, { GlassButton(instead, usePassword, modifier = Modifier.fillMaxWidth()) }) {
        server()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Shared.drawable.ic_quick_connect, Colors.Text, Modifier.size(24.dp))
            Title(stringResource(Shared.string.quick_connect_title))
        }
        Label(stringResource(R.string.quick_connect_how), TextStyles.Body, Colors.Secondary, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Code((state as? QuickConnectState.Waiting)?.code.orEmpty())
            when (state) {
                is QuickConnectState.Waiting -> Waiting(state.remaining)
                is QuickConnectState.Failed -> Problem(stringResource(state.error.text()))
                else -> {}
            }
        }
    }
}

@Composable
private fun Code(code: String) {
    val spoken = stringResource(Shared.string.quick_connect_code, code.toList().joinToString(" "))

    Row(
        Modifier.widthIn(max = 328.dp).clearAndSetSemantics { if (code.isNotEmpty()) contentDescription = spoken },
        Arrangement.spacedBy(8.dp),
    ) {
        code.padEnd(DIGITS).forEach { Digit(it.toString()) }
    }
}

@Composable
private fun RowScope.Digit(digit: String) {
    val shape = RoundedCornerShape(12.dp)

    Box(
        Modifier.weight(1f).height(64.dp).background(Colors.Glass, shape).border(1.dp, Colors.GlassLine, shape),
        Alignment.Center,
    ) {
        Label(digit, TextStyles.CodeDigit, Colors.Text)
    }
}

@Composable
private fun Waiting(left: Duration) {
    val (minutes, seconds) = left.toComponents { minutes, seconds, _ -> minutes.toInt() to seconds }

    Row(Modifier.widthIn(max = 328.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Spinner(18.dp)
            Label(stringResource(Shared.string.quick_connect_waiting), TextStyles.Status, Colors.Secondary)
        }
        Label(stringResource(Shared.string.quick_connect_expires, minutes, seconds), TextStyles.Status, Colors.Faint)
    }
}
