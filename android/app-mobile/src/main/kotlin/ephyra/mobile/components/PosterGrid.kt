package ephyra.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.mobile.R
import ephyra.mobile.ui.CardLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.sizes
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.rememberShimmerState
import ephyra.shared.ui.theme.Colors
import kotlinx.coroutines.flow.filterNotNull

/** How many posters before the end the list gets longer */
private const val NEAR_END = 40

/** What a grid of posters says. A [heading] is over the first of the items that have the same one */
class GridTexts(val detail: (Item) -> String, val heading: (Item) -> String? = { null })

/** All [items] of a list under its [header], which scrolls with them, away from the [edges] of the page. [more] makes the list longer */
@Composable
fun PosterGrid(
    items: List<Item>,
    texts: GridTexts,
    more: () -> Unit,
    open: (ItemId) -> Unit,
    edges: PaddingValues,
    state: LazyGridState = rememberLazyGridState(),
    header: @Composable () -> Unit,
) {
    Columns(edges) { columns, look ->
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize(),
            state,
            edges,
            horizontalArrangement = Arrangement.spacedBy(sizes().betweenCards),
            verticalArrangement = Arrangement.spacedBy(sizes().betweenLines),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
            for ((heading, group) in items.groupBy(texts.heading)) {
                if (heading != null) item(heading, span = { GridItemSpan(maxLineSpan) }) { Heading(heading) }
                items(group.size, key = { group[it].id }) { Poster(group[it], texts.detail(group[it]), look) { open(group[it].id) } }
            }
        }
    }
    WhenNearEnd(state, more)
}

/** The [header] of a list alone, over what is there in place of the posters */
@Composable
fun UnderHeader(header: @Composable () -> Unit, edges: PaddingValues, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(edges),
        Arrangement.spacedBy(sizes().betweenLines),
    ) {
        header()
        content()
    }
}

/** While they load. As many as fill a screen */
@Composable
fun PosterShapes() {
    val shimmer = rememberShimmerState()

    Columns(PaddingValues()) { columns, look ->
        Column(verticalArrangement = Arrangement.spacedBy(sizes().betweenLines)) {
            repeat(4) {
                Row(horizontalArrangement = Arrangement.spacedBy(sizes().betweenCards)) { repeat(columns) { CardShape(shimmer, look) } }
            }
        }
    }
}

/** As many posters as fit between the [edges], and how they look then */
@Composable
private fun Columns(edges: PaddingValues, content: @Composable (columns: Int, look: CardLook) -> Unit) {
    val direction = LocalLayoutDirection.current
    val sizes = sizes()

    BoxWithConstraints {
        val space = maxWidth - edges.calculateStartPadding(direction) - edges.calculateEndPadding(direction)
        val columns = sizes.columns(space)
        content(columns, sizes.gridPoster(space, columns))
    }
}

private val OverHeading = 8.dp

@Composable
private fun Heading(text: String) {
    Label(text, TextStyles.Heading, Colors.Text, maxLines = 1, Modifier.padding(top = OverHeading).semantics { heading() })
}

/** How high it is */
fun Density.gridHeading() = OverHeading + heightOf(TextStyles.Heading)

@Composable
private fun Poster(item: Item, detail: String, look: CardLook, open: () -> Unit) {
    PosterCard(item.poster, item.name, detail, open, look) {
        item.unwatchedCount?.toInt()?.takeIf { it > 0 }?.let { Badge(it) }
    }
}

/** How many episodes of a series are left to watch */
@Composable
private fun BoxScope.Badge(unwatched: Int) {
    val says = pluralStringResource(R.plurals.browse_unwatched, unwatched, unwatched)

    Box(
        Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .background(Colors.Primary, CircleShape)
            .sizeIn(minWidth = 21.dp, minHeight = 21.dp)
            .padding(horizontal = 5.dp)
            .clearAndSetSemantics { contentDescription = says },
        Alignment.Center,
    ) { Label("$unwatched", TextStyles.Badge, Colors.OnPrimary, maxLines = 1) }
}

/** Once for each length of the list */
@Composable
private fun WhenNearEnd(state: LazyGridState, more: () -> Unit) {
    val latest by rememberUpdatedState(more)

    LaunchedEffect(state) {
        snapshotFlow {
            val shown = state.layoutInfo
            val last = shown.visibleItemsInfo.lastOrNull()?.index ?: 0
            shown.totalItemsCount.takeIf { it > 0 && last >= it - NEAR_END } // It has none before it was drawn
        }.filterNotNull().collect { latest() }
    }
}
