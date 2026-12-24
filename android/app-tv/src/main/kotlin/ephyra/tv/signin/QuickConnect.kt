package ephyra.tv.signin

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.signin.QuickConnectState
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
            Icon(R.drawable.ic_quick_connect, Colors.Text)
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
                Waiting(state.left)
            }
            is QuickConnectState.Failed -> {
                Code("")
                Label(stringResource(state.problem.text()), TextStyles.FieldHint, Colors.Problem)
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
            Spinner()
            Label(stringResource(Shared.string.quick_connect_waiting), TextStyles.Status, Colors.Secondary)
        }
        Label(stringResource(Shared.string.quick_connect_expires, minutes, seconds), TextStyles.Countdown, Colors.Faint)
    }
}

@Composable
private fun Spinner() {
    val turning = rememberInfiniteTransition()
    val angle = turning.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)))

    Spacer(
        Modifier
            .size(11.dp)
            .graphicsLayer { rotationZ = angle.value }
            .padding(1.dp)
            .drawBehind {
                val line = Stroke(1.1.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Colors.Secondary, alpha = .3f, style = line)
                drawArc(Colors.Secondary, startAngle = -90f, sweepAngle = 90f, useCenter = false, style = line)
            },
    )
}
