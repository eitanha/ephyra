package ephyra.tv.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.shared.features.HomeRowFormatter
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.browse.BrowseFormatter
import ephyra.shared.features.browse.SeeAllViewModel
import ephyra.shared.features.filter
import ephyra.tv.components.BarPage
import ephyra.tv.components.Page
import ephyra.tv.ui.startFocus

/** All of what a row of Home shows the start of */
@Composable
fun SeeAllScreen(
    viewModel: SeeAllViewModel,
    row: HomeRowType.ByKind,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
    open: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val items by viewModel.items.items.collectAsStateWithLifecycle()
    val count by viewModel.items.count.collectAsStateWithLifecycle()

    val resources = LocalResources.current
    val texts = remember(resources, row) { BrowseFormatter(resources, row.kind) }
    val title = remember(resources, row) { HomeRowFormatter(resources).title(row) }
    val sort = remember(row) { row.filter().sort }
    val grid = rememberGrid(texts)

    val list = viewModel.items
    val error = items.error
    val (posters, notice) = remember { FocusRequester.createRefs() }

    fun leave(by: Key) = error != null && (by == Key.DirectionUp || by == Key.DirectionRight) && notice.requestFocus()

    BarPage(bar) { inBar ->
        Page(items, list::retry, signIn, notice = null, loading = { PosterShapes() }) { shown ->
            val start = Modifier.startFocus(inBar)
            when {
                shown.isEmpty() -> Nothing(texts.empty, list::retry, start)
                else -> PosterGrid(grid, shown, sort, list::loadMore, open, start.focusRequester(posters), ::leave)
            }
        }
        SeeAllHeader(title, count.value?.let(texts::count), grid::scrolled) {
            when {
                error == null -> SortLabel(texts.sortName(sort), Modifier.scrollsAway(grid::scrolled))
                items.value != null -> HeaderNotice(error, posters, list::retry, signIn, Modifier.focusRequester(notice))
            }
        }
    }
}
