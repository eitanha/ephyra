package ephyra.tv.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.shared.browse.Browsing
import ephyra.tv.R
import ephyra.tv.components.Chip
import ephyra.tv.components.outline
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts

/** Under the bar, over the posters. It leaves when they move up, which is [scrolled], in pixels */
fun Modifier.header(scrolled: () -> Int) = fillMaxWidth().padding(top = 70.dp).graphicsLayer {
    val moved = scrolled().toFloat()
    alpha = (1f - moved / 45.dp.toPx()).coerceAtLeast(0f)
    translationY = -moved
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** The genres, of which one is on, and what the posters are sorted by. [order] is where the last one is, and [down] the posters */
@Composable
fun BrowseHeader(
    browsing: Browsing,
    genres: List<String>,
    sort: String?,
    chooseGenre: (String?) -> Unit,
    nextSort: () -> Unit,
    order: FocusRequester,
    down: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val choices = remember(genres) { listOf(null) + genres }
    val parts = rememberParts()

    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        with(parts) {
            LazyRow(
                Modifier.weight(1f).parts(),
                contentPadding = PaddingValues(start = 48.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(choices) { index, genre ->
                    val text = genre ?: stringResource(R.string.browse_all)
                    Chip(text, { chooseGenre(genre) }, on = genre == browsing.genre, 26.dp, Modifier.part(index).leadsTo(down))
                }
            }
        }
        if (sort != null) SortButton(sort, nextSort, Modifier.padding(end = 38.dp).focusRequester(order).leadsTo(down))
    }
}

/** The posters are not found by their position, because their part of the page is as big as the screen */
private fun Modifier.leadsTo(posters: FocusRequester) = focusProperties { down = posters }

/** The name of a list that has a page of its own, how long it is, and what it is sorted by */
@Composable
fun SeeAllHeader(title: String, count: String?, sort: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 48.dp), Arrangement.spacedBy(10.dp)) {
        Label(title, TextStyles.ListTitle, Colors.Text, lines = 1, modifier = Modifier.alignByBaseline().semantics { heading() })
        if (count != null) Label(count, TextStyles.Facts, Colors.Detail, lines = 1, modifier = Modifier.alignByBaseline())
        Row(Modifier.weight(1f).align(Alignment.CenterVertically), Arrangement.spacedBy(5.dp, Alignment.End), Alignment.CenterVertically) {
            Icon(R.drawable.ic_sort, Colors.Secondary)
            Label(sort, TextStyles.Status, Colors.Secondary, lines = 1)
        }
    }
}

/** Goes on to the next order each time. The design has no menu for it on a TV */
@Composable
private fun SortButton(text: String, press: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val color = if (focused) Colors.Focus else Colors.Secondary

    Row(
        modifier
            .height(26.dp)
            .drawBehind { if (focused) outline(Colors.Focus, 1.5.dp) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(horizontal = 10.dp),
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Icon(R.drawable.ic_sort, color)
        Label(text, TextStyles.Status, color, lines = 1)
    }
}
