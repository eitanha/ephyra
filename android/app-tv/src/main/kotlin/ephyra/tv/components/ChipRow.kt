package ephyra.tv.components

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.texts.line
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.staysInRow

/**
 * One line of chips. The one with the remote stays at the left, and the row slides under it. It opens at the chip [first], and
 * later at the one the remote was on. Each is an element, because there are few and they do not move while a key is held.
 */
@Composable
fun <T> ChipRow(
    items: List<T>,
    modifier: Modifier = Modifier,
    first: Int = 0,
    gap: Dp = 6.dp,
    edge: Dp = 16.dp,
    chip: @Composable (T, Modifier) -> Unit,
) {
    val start = remember { first } // Another one later must not move the chips under the user
    val parts = rememberParts(start)
    val list = rememberLazyListState(start)
    val left = with(LocalDensity.current) { edge.toPx() }

    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(left) { AtTheLeft(left) }) {
        with(parts) {
            LazyRow(
                modifier.staysInRow().parts(),
                list,
                PaddingValues(horizontal = edge),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(items) { index, item -> chip(item, Modifier.part(index)) }
            }
        }
    }
}

private class AtTheLeft(private val left: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - left
}
