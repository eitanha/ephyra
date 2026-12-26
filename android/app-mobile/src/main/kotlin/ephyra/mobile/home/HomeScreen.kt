package ephyra.mobile.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.CardRow
import ephyra.mobile.components.Nothing
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterCard
import ephyra.mobile.components.RowShapes
import ephyra.mobile.components.WideCard
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.features.HomeRowFormatter
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.Home
import ephyra.shared.features.home.HomeRow
import ephyra.shared.features.home.HomeViewModel
import ephyra.shared.ui.components.rememberShimmerState
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.progress

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    bar: @Composable () -> Unit,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (HomeRowType.ByKind) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.home.collectAsStateWithLifecycle()

    BarPage(bar) {
        Page(state, viewModel::retry, signIn, PaddingValues(top = sizes().bar), loading = { HomeShapes() }) { home ->
            if (home.featured == null) Nothing(stringResource(Shared.string.home_empty), viewModel::retry) else HomeContent(home, play, open, seeAll)
        }
    }
}

@Composable
fun HomeContent(home: Home, play: (Item) -> Unit, open: (Item) -> Unit, seeAll: (HomeRowType.ByKind) -> Unit) {
    val resources = LocalResources.current
    val names = remember(resources) { HomeRowFormatter(resources) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = upAndDown(pageEdges(sizes().homeTop)),
        verticalArrangement = Arrangement.spacedBy(sizes().section),
    ) {
        home.featured?.let { item(key = "featured") { Featured(it, play, open, Modifier.padding(sideEdges())) } }
        items(home.rows, key = { names.title(it.type) }) { row -> Row(row, names.title(row.type), open, seeAll) }
    }
}

/** What is above Featured, without Android's bar */
val Sizes.homeTop get() = bar + 4.dp

/** How the cards of a row look */
fun Sizes.look(row: HomeRowType) = when (row) {
    HomeRowType.ContinueWatching -> wideCard
    is HomeRowType.ByKind -> poster
}

/** What the card of an item shows in this row */
fun HomeRowType.picture(of: Item) = when (this) {
    HomeRowType.ContinueWatching -> of.backdrop ?: of.poster
    is HomeRowType.ByKind -> of.poster
}

/** The rows go from one side of the screen to the other */
private fun upAndDown(edges: PaddingValues) = PaddingValues(top = edges.calculateTopPadding(), bottom = edges.calculateBottomPadding())

@Composable
private fun Row(row: HomeRow, name: String, open: (Item) -> Unit, seeAll: (HomeRowType.ByKind) -> Unit) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemFormatter(resources) }
    val title = row.type
    val look = sizes().look(title)

    CardRow(name, row.items, if (row.hasMore && title is HomeRowType.ByKind) ({ seeAll(title) }) else null) { item ->
        val picture = title.picture(item)
        when (title) {
            HomeRowType.ContinueWatching -> WideCard(picture, texts.title(item), texts.progress(item), { open(item) }, look, item.progress())
            is HomeRowType.ByKind -> PosterCard(picture, item.name, item.year?.toString(), { open(item) }, look)
        }
    }
}

/** Home while it loads. It does not scroll, and only what fits is there */
@Composable
private fun HomeShapes() {
    val shimmer = rememberShimmerState()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = false).statusBarsPadding().padding(top = sizes().homeTop),
        Arrangement.spacedBy(sizes().section),
    ) {
        FeaturedShape(shimmer, Modifier.padding(sideEdges()))
        RowShapes(shimmer, sizes().wideCard)
    }
}
