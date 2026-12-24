package ephyra.tv.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.shared.browse.BrowseViewModel
import ephyra.shared.browse.Browsing
import ephyra.shared.core.UiState
import ephyra.tv.R
import ephyra.tv.components.BarPage
import ephyra.tv.components.GlassButton
import ephyra.tv.components.Page
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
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
    val browsing by viewModel.browsing.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val list = viewModel.list(browsing)
    val items by key(browsing) { list.items.collectAsStateWithLifecycle() }
    val count by key(browsing) { list.count.collectAsStateWithLifecycle() }

    val resources = LocalResources.current
    val texts = remember(resources, kind) { BrowseTexts(resources, kind) }
    val actions = BrowseActions(viewModel::chooseGenre, viewModel::nextSort, list::more, list::tryAgain, open, signIn)

    BrowseContent(browsing, genres.value.orEmpty(), items, count.value, texts, actions, bar)
}

/** The header is always there. The posters under it start at their top again when the user picks something else */
@Composable
fun BrowseContent(
    browsing: Browsing,
    genres: List<String>,
    items: UiState<List<Item>>,
    count: Int?,
    texts: BrowseTexts,
    actions: BrowseActions,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
) {
    val (header, order) = remember { FocusRequester.createRefs() }
    val grid = key(browsing) { rememberGrid(texts) }
    // The notice of a problem takes its place
    val sorted = if (items.error == null) texts.sorted(browsing.sort, count) else null

    BarPage({ _, modifier -> bar(header, modifier) }) { inBar ->
        BarPage({ down, modifier ->
            BrowseHeader(
                browsing,
                genres,
                sorted,
                actions.chooseGenre,
                actions.nextSort,
                order,
                down,
                modifier.header(grid::scrolled).focusRequester(header),
            )
        }) { inHeader ->
            /** The order is over the last posters of a line, and the genres over the others */
            fun up() = (if (sorted != null && grid.column >= COLUMNS - 2) order else header).requestFocus()

            /** The button goes away with the genre, and the remote must not */
            fun showAll() {
                header.requestFocus()
                actions.chooseGenre(null)
            }

            Page(items, actions.tryAgain, actions.signIn, loading = { PosterShapes() }) { shown ->
                val start = Modifier.startFocus { inBar() || inHeader() }

                when {
                    shown.isNotEmpty() -> key(browsing) {
                        PosterGrid(grid, shown, browsing.sort, actions.more, actions.open, start, ::up)
                    }
                    browsing.genre != null -> NoMatch(texts.noMatch, ::showAll, start)
                    else -> Nothing(texts.nothing, actions.tryAgain, start)
                }
            }
        }
    }
}

@Composable
private fun NoMatch(title: String, showAll: () -> Unit, modifier: Modifier) = Message {
    Label(title, TextStyles.ListTitle, Colors.Text)
    Label(stringResource(R.string.browse_no_match_hint), TextStyles.Description, Colors.Secondary)
    PrimaryButton(stringResource(R.string.browse_show_all), showAll, modifier = modifier)
}

/** As on Home, when there is nothing at all */
@Composable
private fun Nothing(text: String, tryAgain: () -> Unit, modifier: Modifier) = Message {
    Label(text, TextStyles.Body, Colors.Label)
    GlassButton(stringResource(R.string.try_again), tryAgain, modifier = modifier)
}

@Composable
private fun Message(content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
