package ephyra.mobile.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.mobile.components.BackButton
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.Nothing
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterGrid
import ephyra.mobile.components.PosterShapes
import ephyra.mobile.components.UnderHeader
import ephyra.mobile.ui.TextStyles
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

private val TitleBar = 60.dp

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
    val top = if (wide) sizes().bar else TitleBar
    val edges = pageEdges(top)
    val header = @Composable {
        if (wide) WideTitle(title, detail, back) else Label(detail, TextStyles.PageDetail, Colors.Detail, lines = 1)
    }

    BarPage(if (wide) bar else ({ PhoneTitle(title, back) }), top) {
        Page(items, list::tryAgain, signIn, PaddingValues(top = top), { UnderHeader(header, edges, it) }, { PosterShapes() }) { shown ->
            when {
                shown.isEmpty() -> Nothing(texts.nothing, list::tryAgain)
                else -> PosterGrid(shown, texts.grid(sort), list::more, open, edges, header = header)
            }
        }
    }
}

@Composable
private fun PhoneTitle(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        BackButton(back)
        Label(title, TextStyles.SectionTitle, Colors.Text, lines = 1, Modifier.semantics { heading() })
    }
}

@Composable
private fun WideTitle(title: String, detail: String, back: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        BackButton(back)
        PageTitle(title, detail)
    }
}
