package ephyra.mobile.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.mobile.R
import ephyra.mobile.components.Chip
import ephyra.mobile.components.DropButton
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionList
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.beyondEdges
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.shared.R as Shared
import ephyra.shared.features.tab
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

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
                Label(count.orEmpty(), TextStyles.PageDetail, Colors.Detail, maxLines = 1, Modifier.weight(1f))
                SortButton(sort, sortText, chooseSort)
            }
        }
    }
}

/** How high it is at least */
fun Density.browseHeader(isWide: Boolean, sizes: Sizes) =
    if (isWide) 20.dp + pageTitle() + 20.dp + sizes.chip else 4.dp + sizes.chip + 12.dp + sizes.chip

/** On a tablet. The [detail] keeps its line while it is not known, so that nothing moves then */
@Composable
fun PageTitle(title: String, detail: String?, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Label(title, TextStyles.LargePageTitle, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
        Label(detail.orEmpty(), TextStyles.LargePageDetail, Colors.Detail, maxLines = 1)
    }
}

fun Density.pageTitle() = heightOf(TextStyles.LargePageTitle) + 6.dp + heightOf(TextStyles.LargePageDetail)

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
private fun SortButton(sort: Sort, text: (Sort) -> String, choose: (Sort) -> Unit) = DropButton(
    text(sort),
    OptionList(
        stringResource(R.string.browse_sort),
        Sort.entries.map { Option(text(it)) },
        selected = sort.ordinal,
        choose = { choose(Sort.entries[it]) },
    ),
    Shared.drawable.ic_sort,
    glass = isWide(),
)
