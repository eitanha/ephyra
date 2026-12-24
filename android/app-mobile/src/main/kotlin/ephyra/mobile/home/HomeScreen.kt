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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.CardRow
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterCard
import ephyra.mobile.components.RowShapes
import ephyra.mobile.components.WideCard
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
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
            if (home.featured == null) Empty(viewModel::tryAgain) else HomeContent(home, play, open, seeAll)
        }
    }
}

@Composable
fun HomeContent(home: Home, play: (Item) -> Unit, open: (Item) -> Unit, seeAll: (RowTitle.OfKind) -> Unit) {
    val resources = LocalResources.current
    val names = remember(resources) { RowTexts(resources) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = upAndDown(pageEdges(top = sizes().bar + 4.dp)),
        verticalArrangement = Arrangement.spacedBy(sizes().section),
    ) {
        home.featured?.let { item(key = "featured") { Featured(it, play, open, Modifier.padding(sideEdges())) } }
        items(home.rows, key = { names.title(it.title) }) { row -> Row(row, names.title(row.title), open, seeAll) }
    }
}

/** The rows go from one side of the screen to the other */
private fun upAndDown(edges: PaddingValues) = PaddingValues(top = edges.calculateTopPadding(), bottom = edges.calculateBottomPadding())

@Composable
private fun Row(row: HomeRow, name: String, open: (Item) -> Unit, seeAll: (RowTitle.OfKind) -> Unit) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemTexts(resources) }
    val title = row.title

    CardRow(name, row.items, if (row.hasMore && title is RowTitle.OfKind) ({ seeAll(title) }) else null) { item ->
        when (title) {
            RowTitle.ContinueWatching -> WideCard(item.backdrop ?: item.poster, texts.title(item), texts.progress(item), item.progress(), { open(item) })
            is RowTitle.OfKind -> PosterCard(item.poster, item.name, item.year?.toString(), { open(item) })
        }
    }
}

@Composable
private fun Empty(tryAgain: () -> Unit) {
    Column(Modifier.padding(horizontal = 32.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Label(stringResource(Shared.string.home_empty), TextStyles.Message, Colors.Label)
        GlassButton(stringResource(Shared.string.try_again), tryAgain, size = ButtonSize.Medium)
    }
}

/** Home while it loads. It does not scroll, and only what fits is there */
@Composable
private fun HomeShapes() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = false).statusBarsPadding().padding(top = sizes().bar + 4.dp),
        Arrangement.spacedBy(sizes().section),
    ) {
        FeaturedShape(Modifier.padding(sideEdges()))
        RowShapes(sizes().wideCard, sizes().wideCard * 9 / 16)
    }
}
