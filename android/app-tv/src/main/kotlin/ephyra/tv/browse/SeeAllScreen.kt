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
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.home.filter
import ephyra.shared.texts.BrowseTexts
import ephyra.shared.texts.RowTexts
import ephyra.tv.components.BarPage
import ephyra.tv.components.Page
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

    val list = viewModel.list
    val error = items.error
    val (posters, notice) = remember { FocusRequester.createRefs() }

    fun leave(by: Key) = error != null && (by == Key.DirectionUp || by == Key.DirectionRight) && notice.requestFocus()

    BarPage(bar) { inBar ->
        Page(items, list::tryAgain, signIn, notice = null, loading = { PosterShapes() }) { shown ->
            val start = Modifier.startFocus(inBar)
            when {
                shown.isEmpty() -> Nothing(texts.nothing, list::tryAgain, start)
                else -> PosterGrid(grid, shown, sort, list::more, open, start.focusRequester(posters), ::leave)
            }
        }
        SeeAllHeader(title, count.value?.let(texts::count), grid::scrolled) {
            when {
                error == null -> SortLabel(texts.sort(sort), Modifier.scrollsAway(grid::scrolled))
                items.value != null -> HeaderNotice(error, posters, list::tryAgain, signIn, Modifier.focusRequester(notice))
            }
        }
    }
}
