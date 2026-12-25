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
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.look.rememberWave
import ephyra.shared.texts.ItemTexts
import ephyra.shared.texts.RowTexts
import ephyra.shared.texts.progress

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    bar: @Composable () -> Unit,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (RowTitle.OfKind) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.home.collectAsStateWithLifecycle()

    BarPage(bar) {
        Page(state, viewModel::tryAgain, signIn, PaddingValues(top = sizes().bar), loading = { HomeShapes() }) { home ->
            if (home.featured == null) Nothing(stringResource(Shared.string.home_empty), viewModel::tryAgain) else HomeContent(home, play, open, seeAll)
        }
    }
}

@Composable
fun HomeContent(home: Home, play: (Item) -> Unit, open: (Item) -> Unit, seeAll: (RowTitle.OfKind) -> Unit) {
    val resources = LocalResources.current
    val names = remember(resources) { RowTexts(resources) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = upAndDown(pageEdges(sizes().homeTop)),
        verticalArrangement = Arrangement.spacedBy(sizes().section),
    ) {
        home.featured?.let { item(key = "featured") { Featured(it, play, open, Modifier.padding(sideEdges())) } }
        items(home.rows, key = { names.title(it.title) }) { row -> Row(row, names.title(row.title), open, seeAll) }
    }
}

/** What is above Featured, without Android's bar */
val Sizes.homeTop get() = bar + 4.dp

/** How the cards of a row look */
fun Sizes.look(row: RowTitle) = when (row) {
    RowTitle.ContinueWatching -> wideCard
    is RowTitle.OfKind -> poster
}

/** What the card of an item shows in this row */
fun RowTitle.picture(of: Item) = when (this) {
    RowTitle.ContinueWatching -> of.backdrop ?: of.poster
    is RowTitle.OfKind -> of.poster
}

/** The rows go from one side of the screen to the other */
private fun upAndDown(edges: PaddingValues) = PaddingValues(top = edges.calculateTopPadding(), bottom = edges.calculateBottomPadding())

@Composable
private fun Row(row: HomeRow, name: String, open: (Item) -> Unit, seeAll: (RowTitle.OfKind) -> Unit) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemTexts(resources) }
    val title = row.title
    val look = sizes().look(title)

    CardRow(name, row.items, if (row.hasMore && title is RowTitle.OfKind) ({ seeAll(title) }) else null) { item ->
        val picture = title.picture(item)
        when (title) {
            RowTitle.ContinueWatching -> WideCard(picture, texts.title(item), texts.progress(item), { open(item) }, look, item.progress())
            is RowTitle.OfKind -> PosterCard(picture, item.name, item.year?.toString(), { open(item) }, look)
        }
    }
}

/** Home while it loads. It does not scroll, and only what fits is there */
@Composable
private fun HomeShapes() {
    val wave = rememberWave()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = false).statusBarsPadding().padding(top = sizes().homeTop),
        Arrangement.spacedBy(sizes().section),
    ) {
        FeaturedShape(wave, Modifier.padding(sideEdges()))
        RowShapes(wave, sizes().wideCard)
    }
}
