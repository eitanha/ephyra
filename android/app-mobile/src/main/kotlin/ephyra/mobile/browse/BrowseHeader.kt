package ephyra.mobile.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.mobile.R
import ephyra.mobile.components.Chip
import ephyra.mobile.components.Choice
import ephyra.mobile.components.Choices
import ephyra.mobile.components.glass
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.beyondEdges
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.mobile.ui.sideEdges
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.session.tab

/** What is over the posters: which there are, how many, and their order. A tablet also has the name of the page */
@Composable
fun BrowseHeader(
    kind: Kind,
    count: String?,
    sort: Sort,
    sortText: (Sort) -> String,
    chooseSort: (Sort) -> Unit,
    genres: @Composable () -> Unit,
) {
    if (isWide()) {
        Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                PageTitle(stringResource(kind.tab().title), count, Modifier.weight(1f))
                SortButton(sort, sortText, chooseSort)
            }
            genres()
        }
    } else {
        Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
            genres()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(count.orEmpty(), TextStyles.PageDetail, Colors.Detail, lines = 1, Modifier.weight(1f))
                SortButton(sort, sortText, chooseSort)
            }
        }
    }
}

/** On a tablet. The [detail] keeps its line while it is not known, so that nothing moves then */
@Composable
fun PageTitle(title: String, detail: String?, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Label(title, TextStyles.LargePageTitle, Colors.Text, lines = 1, Modifier.semantics { heading() })
        Label(detail.orEmpty(), TextStyles.LargePageDetail, Colors.Detail, lines = 1)
    }
}

/** "All" and then every genre, from one side of the screen to the other */
@Composable
fun Genres(genres: List<String>, chosen: String?, choose: (String?) -> Unit, state: LazyListState) {
    val edges = sideEdges()

    LazyRow(Modifier.beyondEdges(edges).fillMaxWidth(), state, edges, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip(stringResource(Shared.string.browse_all), on = chosen == null, { choose(null) }) }
        items(genres) { genre -> Chip(genre, on = genre == chosen, { choose(genre) }) }
    }
}

@Composable
private fun SortButton(sort: Sort, text: (Sort) -> String, choose: (Sort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val wide = isWide()

    Box {
        Row(
            Modifier
                .press({ open = true }, PressLook.Glass)
                .then(if (wide) Modifier.glass().padding(horizontal = 16.dp) else Modifier.padding(horizontal = 4.dp))
                .heightIn(min = if (wide) 44.dp else 36.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Icon(Shared.drawable.ic_sort, Colors.OnGlass, Modifier.size(16.dp))
            Label(text(sort), if (wide) TextStyles.LargeBarTab else TextStyles.BarTab, Colors.OnGlass, lines = 1)
            Icon(Shared.drawable.ic_down, Colors.OnGlass, Modifier.size(14.dp))
        }
        Choices(
            open,
            stringResource(R.string.browse_sort),
            Sort.entries.map { Choice(text(it)) },
            selected = sort.ordinal,
            choose = { choose(Sort.entries[it]) },
            close = { open = false },
        )
    }
}
