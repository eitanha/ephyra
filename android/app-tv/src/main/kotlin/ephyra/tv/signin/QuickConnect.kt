package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.features.signin.QuickConnectState
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.Spinner
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import ephyra.tv.R
import ephyra.tv.ui.TextStyles
import kotlin.time.Duration

/** How many digits a code has, to draw their places before it is here */
private const val DIGITS = 6

/** Signing in with a code, the left half of the page */
@Composable
fun QuickConnect(state: QuickConnectState, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Shared.drawable.ic_quick_connect, Colors.Text)
            Label(
                stringResource(Shared.string.quick_connect_title),
                TextStyles.SectionTitle,
                Colors.Text,
                modifier = Modifier.semantics { heading() },
            )
        }
        Label(stringResource(R.string.quick_connect_how), TextStyles.Body, Colors.Label)

        when (state) {
            is QuickConnectState.Waiting -> {
                Code(state.code)
                Waiting(state.remaining)
            }
            is QuickConnectState.Failed -> {
                Code("")
                Label(stringResource(state.error.text()), TextStyles.FieldHint, Colors.Error)
            }
            else -> Code("")
        }
    }
}

@Composable
private fun Code(code: String) {
    val spoken = stringResource(Shared.string.quick_connect_code, code.toList().joinToString(" "))

    Row(
        Modifier.clearAndSetSemantics { if (code.isNotEmpty()) contentDescription = spoken },
        Arrangement.spacedBy(6.dp),
    ) {
        code.padEnd(DIGITS).forEach { Digit(it.toString()) }
    }
}

@Composable
private fun Digit(digit: String) {
    val shape = RoundedCornerShape(7.dp)

    Box(
        Modifier.size(34.dp, 46.dp).background(Colors.Glass, shape).border(.5.dp, Colors.GlassLine, shape),
        Alignment.Center,
    ) {
        Label(digit, TextStyles.CodeDigit, Colors.Text)
    }
}

@Composable
private fun Waiting(left: Duration) {
    val (minutes, seconds) = left.toComponents { minutes, seconds, _ -> minutes.toInt() to seconds }

    Row(Modifier.fillMaxWidth().padding(end = 26.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spinner(11.dp)
            Label(stringResource(Shared.string.quick_connect_waiting), TextStyles.Status, Colors.Secondary)
        }
        Label(stringResource(Shared.string.quick_connect_expires, minutes, seconds), TextStyles.Countdown, Colors.Faint)
    }
}
