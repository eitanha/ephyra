package ephyra.shared.look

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
import androidx.compose.ui.unit.Dp

/** While something takes its time */
@Composable
fun Spinner(side: Dp, modifier: Modifier = Modifier) {
    val turning = rememberInfiniteTransition()
    val angle by turning.animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)))

    Spacer(
        modifier.size(side).drawBehind {
            val line = Stroke(size.width / 10, cap = StrokeCap.Round)
            inset(size.width / 8) {
                drawCircle(Colors.Secondary.copy(alpha = .3f), style = line)
                drawArc(Colors.Secondary, angle - 90f, sweepAngle = 90f, useCenter = false, style = line)
            }
        },
    )
}
