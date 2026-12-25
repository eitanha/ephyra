package ephyra.mobile.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.mobile.components.BackButton
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.Nothing
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterGrid
import ephyra.mobile.components.PosterShapes
import ephyra.mobile.components.TITLE_BAR
import ephyra.mobile.components.TitleBar
import ephyra.mobile.components.UnderHeader
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.browse.SeeAllViewModel
import ephyra.shared.home.RowTitle
import ephyra.shared.home.filter
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.texts.BrowseTexts
import ephyra.shared.texts.RowTexts

/** All of what a row of Home shows the start of. A phone has the name of the row in place of the [bar] */
@Composable
fun SeeAllScreen(
    viewModel: SeeAllViewModel,
    row: RowTitle.OfKind,
    bar: @Composable () -> Unit,
    open: (ItemId) -> Unit,
    back: () -> Unit,
    signIn: () -> Unit,
) {
    val list = viewModel.list
    val items by list.items.collectAsStateWithLifecycle()
    val count by list.count.collectAsStateWithLifecycle()

    val resources = LocalResources.current
    val texts = remember(resources, row) { BrowseTexts(resources, row.kind) }
    val title = remember(resources, row) { RowTexts(resources).title(row) }
    val sort = remember(row) { row.filter().sort }
    val detail = texts.sorted(sort, count.value)

    val wide = isWide()
    val top = sizes().seeAllTop(wide)
    val edges = pageEdges(top)
    val header = @Composable {
        if (wide) WideTitle(title, detail, back) else Label(detail, TextStyles.PageDetail, Colors.Detail, lines = 1)
    }

    BarPage(if (wide) bar else ({ TitleBar(title, back) }), top) {
        Page(items, list::tryAgain, signIn, PaddingValues(top = top), { UnderHeader(header, edges, it) }, { PosterShapes() }) { shown ->
            when {
                shown.isEmpty() -> Nothing(texts.nothing, list::tryAgain)
                else -> PosterGrid(shown, texts.grid(sort), list::more, open, edges, header = header)
            }
        }
    }
}

/** What is above the page, without Android's bar */
fun Sizes.seeAllTop(isWide: Boolean) = if (isWide) bar else TITLE_BAR

/** How high its header is */
fun Density.seeAllHeader(isWide: Boolean) = if (isWide) 12.dp + 44.dp + pageTitle() else heightOf(TextStyles.PageDetail)

@Composable
private fun WideTitle(title: String, detail: String, back: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        BackButton(back)
        PageTitle(title, detail)
    }
}
