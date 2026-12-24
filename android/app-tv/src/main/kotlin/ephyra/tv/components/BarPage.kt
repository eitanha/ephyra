package ephyra.tv.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.tv.ui.Parts

private const val CONTENT = 0
private const val BAR = 1

/**
 * A page with the [bar] at its top, which gets where Down leads to. The content gets whether the user is in the bar, so that it
 * does not take the remote away from there when it arrives.
 *
 * Android gives the remote to a page as soon as the one before it is gone, and takes the first thing that can have it. Before the
 * content is there, that would be the bar. So the page says where the remote enters: in the content, or in the [Waiting] place until
 * that can have it. Whether the user is in the bar is only known while the page shows, so coming back never ends in the bar.
 */
@Composable
fun BarPage(
    bar: @Composable (down: FocusRequester, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (inBar: () -> Boolean) -> Unit,
) {
    val parts = remember { Parts(mutableIntStateOf(CONTENT)) }
    val page = remember { FocusRequester() }
    val top = remember { FocusRequester() }
    val waiting = remember { Waiting() }

    fun enter() {
        val here = if (parts.last == BAR) top else page
        if (!here.requestFocus()) waiting.takeRemote()
    }

    with(parts) {
        Box(modifier.fillMaxSize().focusProperties { onEnter = { enter() } }.focusGroup(), Alignment.Center) {
            Box(Modifier.fillMaxSize().part(CONTENT).focusRequester(page).focusGroup()) { content { parts.last == BAR } }
            WaitingPlace(waiting)
            Box(Modifier.align(Alignment.TopStart)) { bar(page, Modifier.part(BAR).focusRequester(top).focusGroup()) }
        }
    }
}

/** A place for the remote that the user cannot go to. It has it from [takeRemote] until something on the page takes it */
private class Waiting {
    val focus = FocusRequester()
    var open = false

    fun takeRemote() {
        open = true
        focus.requestFocus()
    }
}

/** In the middle of the page, so that Up leads to the bar */
@Composable
private fun WaitingPlace(waiting: Waiting) {
    val name = stringResource(Shared.string.loading)

    Spacer(
        Modifier
            .size(1.dp)
            .semantics { contentDescription = name }
            .focusRequester(waiting.focus)
            .onFocusChanged { waiting.open = it.isFocused }
            .focusProperties { canFocus = waiting.open }
            .focusable(),
    )
}
