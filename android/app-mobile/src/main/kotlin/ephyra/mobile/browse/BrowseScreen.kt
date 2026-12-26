package ephyra.mobile.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.GridTexts
import ephyra.mobile.components.Message
import ephyra.mobile.components.Nothing
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterGrid
import ephyra.mobile.components.PosterShapes
import ephyra.mobile.components.UnderHeader
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.features.browse.BrowseFormatter
import ephyra.shared.features.browse.BrowseViewModel

/** All movies, or all shows */
@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    kind: Kind,
    bar: @Composable () -> Unit,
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
    val genreRow = rememberLazyListState() // Here, so that it stays where it is while other posters load
    val top = sizes().bar
    val edges = pageEdges(top)

    val header = @Composable {
        BrowseHeader(kind, count.value?.let(texts::count), browsing.sort, texts::sortName, viewModel::selectSort) {
            Genres(genres.value.orEmpty(), browsing.genre, viewModel::selectGenre, genreRow)
        }
    }

    BarPage(bar, shows = browsing.key) {
        Page(items, list::retry, signIn, PaddingValues(top = top), { UnderHeader(header, edges, it) }, { PosterShapes() }) { shown ->
            when {
                shown.isNotEmpty() -> key(browsing.key) { // Other posters start at their top
                    PosterGrid(shown, texts.grid(browsing.sort), list::loadMore, open, edges, header = header)
                }
                browsing.genre == null -> Nothing(texts.empty, list::retry)
                else -> UnderHeader(header, edges) { NoMatch(texts.noMatches) { viewModel.selectGenre(null) } }
            }
        }
    }
}

fun BrowseFormatter.grid(sort: Sort) = GridTexts(::cardDetail) { heading(it, sort) }

@Composable
private fun NoMatch(title: String, showAll: () -> Unit) {
    Message(title, stringResource(Shared.string.browse_no_match_hint), Modifier.padding(top = 80.dp)) {
        GlassButton(stringResource(Shared.string.browse_show_all), showAll, size = ButtonSize.Medium)
    }
}
