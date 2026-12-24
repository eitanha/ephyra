package ephyra.tv.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.home.filter
import ephyra.tv.components.BarPage
import ephyra.tv.components.Page
import ephyra.tv.components.RowTexts
import ephyra.tv.ui.startFocus

/** All of what a row of Home shows the start of */
@Composable
fun SeeAllScreen(
    viewModel: SeeAllViewModel,
    row: RowTitle.OfKind,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
    open: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val items by viewModel.list.items.collectAsStateWithLifecycle()
    val count by viewModel.list.count.collectAsStateWithLifecycle()

    val resources = LocalResources.current
    val texts = remember(resources, row) { BrowseTexts(resources, row.kind) }
    val title = remember(resources, row) { RowTexts(resources).title(row) }
    val sort = remember(row) { row.filter().sort }
    val grid = rememberGrid(texts)

    BarPage(bar) { inBar ->
        Page(items, viewModel.list::tryAgain, signIn, loading = { PosterShapes() }) { shown ->
            PosterGrid(grid, shown, sort, viewModel.list::more, open, Modifier.startFocus(inBar))
        }
        SeeAllHeader(title, count.value?.let(texts::count), texts.sort(sort), Modifier.header(grid::scrolled))
    }
}
