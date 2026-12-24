package ephyra.tv.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.dp
import ephyra.shared.look.Colors

/** While the film loads */
@Composable
fun Spinner(modifier: Modifier = Modifier) {
    val turning = rememberInfiniteTransition()
    val angle by turning.animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)))

    Spacer(
        modifier.size(44.dp).drawBehind {
            val line = Stroke(4.4.dp.toPx(), cap = StrokeCap.Round)
            inset(5.5.dp.toPx()) {
                drawCircle(Colors.Secondary.copy(alpha = .3f), style = line)
                drawArc(Colors.Secondary, angle - 90f, sweepAngle = 90f, useCenter = false, style = line)
            }
        },
    )
}
