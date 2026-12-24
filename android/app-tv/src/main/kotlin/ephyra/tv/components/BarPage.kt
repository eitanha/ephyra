package ephyra.tv.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.startFocus

private const val CONTENT = 0
private const val BAR = 1

/**
 * A page with the [bar] at its top, which gets where Down leads to. The content gets whether the user went to the bar, so that
 * it does not take the remote away from there when it arrives.
 */
@Composable
fun BarPage(
    bar: @Composable (down: FocusRequester, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (inBar: () -> Boolean) -> Unit,
) {
    val parts = rememberParts(first = CONTENT)
    val page = remember { FocusRequester() }
    val startsInBar = remember { parts.last == BAR }
    var used by remember { mutableStateOf(false) }

    /**
     * While the page loads, the bar is all there is, and Android puts the remote there by itself. That does not count, and
     * neither does letting go of the key that opened the page.
     */
    fun inBar() = parts.last == BAR && (startsInBar || used)

    with(parts) {
        Box(modifier.fillMaxSize().onPreviewKeyEvent { used = used || it.type == KeyEventType.KeyDown; false }) {
            Box(Modifier.part(CONTENT).focusRequester(page).focusGroup()) { content(::inBar) }
            bar(page, Modifier.part(BAR).startFocus(elsewhere = { !startsInBar }).focusGroup())
        }
    }
}
