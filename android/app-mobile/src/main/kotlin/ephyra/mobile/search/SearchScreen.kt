package ephyra.mobile.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.mobile.R
import ephyra.mobile.components.BackButton
import ephyra.mobile.components.GridTexts
import ephyra.mobile.components.Message
import ephyra.mobile.components.Page
import ephyra.mobile.components.PosterGrid
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.WhenTyped
import ephyra.mobile.ui.belowEdges
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.features.search.SearchResults
import ephyra.shared.features.search.SearchViewModel
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors

/** Finds movies and series by their name, while the user types it. A tablet has the [bar] over it, and a phone has [back] */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    server: String?,
    bar: @Composable () -> Unit,
    open: (ItemId) -> Unit,
    back: () -> Unit,
    signIn: () -> Unit,
) {
    val found by viewModel.results.collectAsStateWithLifecycle()
    val text = rememberTextFieldState()

    WhenTyped(text, viewModel::search)
    Column(Modifier.fillMaxSize().background(Colors.Ground).statusBarsPadding()) {
        val wide = isWide()

        if (wide) Box(Modifier.padding(sideEdges()).height(sizes().bar)) { bar() }
        Row(Modifier.padding(sideEdges()).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!wide) BackButton(back)
            SearchField(text, Modifier.weight(1f))
        }
        when (val now = found) {
            null -> Start(server)
            else -> key(now.query) { Results(now, open, signIn) }
        }
    }
}

@Composable
private fun Start(server: String?) {
    val text = if (server == null) stringResource(R.string.search_start_unknown) else stringResource(R.string.search_start, server)

    InPlaceOfResults { Label(text, TextStyles.Message, Colors.Secondary, modifier = Modifier.widthIn(max = 280.dp)) }
}

/** In the upper part of what the keyboard leaves free. That can be very little, so it scrolls too */
@Composable
private fun InPlaceOfResults(text: @Composable () -> Unit) = BoxWithConstraints(Modifier.padding(belowEdges()).fillMaxSize()) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(top = maxHeight / 5),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { text() }
}

@Composable
private fun Results(found: SearchResults, open: (ItemId) -> Unit, signIn: () -> Unit) {
    val items by found.items.items.collectAsStateWithLifecycle()
    val count by found.items.count.collectAsStateWithLifecycle()
    val kinds = kindTexts()

    Page(items, found.items::retry, signIn) { shown ->
        when {
            shown.isEmpty() -> InPlaceOfResults {
                Message(stringResource(R.string.search_nothing, found.query), stringResource(R.string.search_nothing_hint))
            }
            else -> PosterGrid(shown, kinds, found.items::loadMore, open, belowEdges()) {
                Label(count.value?.let { pluralStringResource(R.plurals.search_results, it, it) }.orEmpty(), TextStyles.PageDetail, Colors.Detail)
            }
        }
    }
}

/** Such as "TV show · 2008" */
@Composable
private fun kindTexts(): GridTexts {
    val resources = LocalResources.current

    return remember(resources) {
        fun kind(item: Item) = resources.getString(if (item.kind == Kind.MOVIE) R.string.search_movie else R.string.search_show)
        GridTexts({ joinParts(kind(it), it.year?.toString()) })
    }
}
