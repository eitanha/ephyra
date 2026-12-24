package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Label

/**
 * A title with a row of cards that scrolls. [seeAll] is null when these are all. The cards have no keys, so a row that the user did
 * not move stays at its start when something new comes first.
 */
@Composable
fun <T> CardRow(
    title: String,
    items: List<T>,
    seeAll: (() -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    card: @Composable (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(sizes().underTitle)) {
        SectionTitle(title, seeAll, Modifier.padding(sideEdges()))
        CardRow(items, state, card)
    }
}

/** The cards alone, for a section with its own title */
@Composable
fun <T> CardRow(items: List<T>, state: LazyListState = rememberLazyListState(), card: @Composable (T) -> Unit) {
    LazyRow(Modifier.fillMaxWidth(), state, sideEdges(), horizontalArrangement = Arrangement.spacedBy(sizes().betweenCards)) {
        items(items) { card(it) }
    }
}

/** The finger can press more than the text of "See all", which does not make the title any higher */
@Composable
fun SectionTitle(title: String, seeAll: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Label(title, sizes().sectionTitle, Colors.Text, lines = 1, Modifier.weight(1f).semantics { heading() })
        if (seeAll != null) {
            Label(
                stringResource(Shared.string.browse_see_all),
                TextStyles.SeeAll,
                Colors.Secondary,
                lines = 1,
                Modifier.press(seeAll, PressLook.Glass).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
