package ephyra.tv.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.R as Shared
import ephyra.shared.features.UiState
import ephyra.shared.features.browse.BrowseFilter
import ephyra.shared.features.browse.BrowseFormatter
import ephyra.shared.features.browse.BrowseViewModel
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.BarPage
import ephyra.tv.components.Page
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

/** What the user can do on the page */
class BrowseActions(
    val chooseGenre: (String?) -> Unit,
    val nextSort: () -> Unit,
    val more: () -> Unit,
    val tryAgain: () -> Unit,
    val open: (ItemId) -> Unit,
    val signIn: () -> Unit,
)

/** All movies, or all shows */
@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    kind: Kind,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
    open: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val browsing by viewModel.filter.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val list = viewModel.items(browsing)
    val items by key(browsing.key) { list.items.collectAsStateWithLifecycle() }
    val count by key(browsing.key) { list.count.collectAsStateWithLifecycle() }

    val resources = LocalResources.current
    val texts = remember(resources, kind) { BrowseFormatter(resources, kind) }
    val nextSort = { viewModel.selectSort(browsing.sort.next()) }
    val actions = BrowseActions(viewModel::selectGenre, nextSort, list::loadMore, list::retry, open, signIn)

    BrowseContent(browsing, genres.value.orEmpty(), items, count.value, texts, actions, bar)
}

/** One button goes through all of them, so the remote needs no menu */
private fun Sort.next() = Sort.entries[(ordinal + 1) % Sort.entries.size]

/** The header is always there. The posters under it start at their top again when the user picks something else */
@Composable
fun BrowseContent(
    browsing: BrowseFilter,
    genres: List<String>,
    items: UiState<List<Item>>,
    count: Int?,
    texts: BrowseFormatter,
    actions: BrowseActions,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
) {
    val (header, end) = remember { FocusRequester.createRefs() }
    val grid = key(browsing.key) { rememberGrid(texts) }

    BarPage({ _, modifier -> bar(header, modifier) }) { inBar ->
        BarPage({ down, modifier ->
            BrowseHeader(browsing, genres, actions.chooseGenre, down, grid::scrolled, modifier.focusRequester(header)) {
                HeaderEnd(items, texts.summary(browsing.sort, count), actions, down, grid::scrolled, Modifier.focusRequester(end))
            }
        }) { inHeader ->
            /** The end of the header is over the last posters of a line, and the genres over the others */
            fun leave(by: Key) = when {
                by == Key.DirectionUp -> (if (grid.column >= COLUMNS - 2) end else header).requestFocus()
                by == Key.DirectionRight && items.error != null -> end.requestFocus()
                else -> false
            }

            /** The button goes away with the genre, and the remote must not */
            fun showAll() {
                header.requestFocus()
                actions.chooseGenre(null)
            }

            Page(items, actions.tryAgain, actions.signIn, notice = null, loading = { PosterShapes() }) { shown ->
                val start = Modifier.startFocus { inBar() || inHeader() }

                when {
                    shown.isNotEmpty() -> key(browsing.key) {
                        PosterGrid(grid, shown, browsing.sort, actions.more, actions.open, start, ::leave)
                    }
                    browsing.genre != null -> NoMatch(texts.noMatches, ::showAll, start)
                    else -> Nothing(texts.empty, actions.tryAgain, start)
                }
            }
        }
    }
}

/** The order, or in its place what went wrong. When there are no posters at all, the page says that itself */
@Composable
private fun HeaderEnd(
    items: UiState<List<Item>>,
    order: String,
    actions: BrowseActions,
    posters: FocusRequester,
    scrolled: () -> Int,
    modifier: Modifier,
) {
    val (shown, error) = items
    when {
        error == null -> SortButton(order, actions.nextSort, modifier.leadsTo(posters).scrollsAway(scrolled))
        shown != null -> HeaderNotice(error, posters, actions.tryAgain, actions.signIn, modifier)
    }
}

@Composable
private fun NoMatch(title: String, showAll: () -> Unit, modifier: Modifier) = Message {
    Label(title, TextStyles.ListTitle, Colors.Text)
    Label(stringResource(Shared.string.browse_no_match_hint), TextStyles.Description, Colors.Secondary)
    PrimaryButton(stringResource(Shared.string.browse_show_all), showAll, modifier = modifier)
}
