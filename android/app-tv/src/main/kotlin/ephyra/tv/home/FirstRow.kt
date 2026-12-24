package ephyra.tv.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Places
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles

/**
 * The row on Home's first screen, which is Continue watching when there is something to continue. It is one element that has the
 * focus and draws the cards on the screen itself. With an element for each card, building a row took the TV longer than a frame.
 */
@Composable
fun FirstRow(
    row: HomeRow,
    places: Places,
    remote: Remote,
    texts: HomeTexts,
    open: (Item) -> Unit,
    seeAll: (RowTitle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberFirstRow(row, places, remote, texts)
    val withProgress = row.title == RowTitle.ContinueWatching

    Column(modifier) {
        Label(
            state.name,
            TextStyles.SectionTitle,
            Colors.Text,
            lines = 1,
            modifier = Modifier.padding(start = 48.dp, bottom = 10.dp).semantics { heading() },
        )
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(CardHeight)
                .onFocusChanged { if (it.isFocused) state.motion.enter() else state.motion.leave() }
                .onKeyEvent {
                    val by = when (it.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> return@onKeyEvent false
                    }
                    if (it.type == KeyEventType.KeyDown) state.step(by)
                    true
                }
                .semantics { contentDescription = state.selected?.let { texts.card(it, withProgress) }.orEmpty() }
                .drawBehind { drawCards(state.motion, state.parts) }
                .clickable(null, indication = null) { state.press(open, seeAll) },
        )
    }
}

@Composable
private fun rememberFirstRow(row: HomeRow, places: Places, remote: Remote, texts: HomeTexts): RowState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val studio = rememberStudio()

    val state = remember(row.title, studio, texts, width) {
        val name = texts.row(row.title)
        val style = CardStyle(1f, withProgress = row.title == RowTitle.ContinueWatching, withAbout = false)
        RowState(name, style, places[name], RowTools(scope, remote, studio, RowSizes(density, 1f, width)))
    }
    SideEffect { state.show(row) }
    LaunchedEffect(state) {
        snapshotFlow { state.parts to state.ahead() }.collect { (_, cards) -> state.prepare(cards) }
    }
    return state
}
