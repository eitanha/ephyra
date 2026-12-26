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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.CoreException
import ephyra.shared.R as Shared
import ephyra.shared.features.browse.BrowseFilter
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.Chip
import ephyra.tv.components.Notice
import ephyra.tv.components.outline
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts

/** Under the bar, over the posters */
private fun Modifier.header() = fillMaxWidth().padding(top = 70.dp).height(26.dp)

/** Leaves when the posters move up, which is [scrolled], in pixels */
fun Modifier.scrollsAway(scrolled: () -> Int) = graphicsLayer {
    val moved = scrolled().toFloat()
    alpha = (1f - moved / 45.dp.toPx()).coerceAtLeast(0f)
    translationY = -moved
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** The posters are not found by their position, because their part of the page is as big as the screen */
fun Modifier.leadsTo(posters: FocusRequester) = focusProperties { down = posters }

/** The genres, of which one is on. [end] is at the right of them, and [down] is where the posters are */
@Composable
fun BrowseHeader(
    browsing: BrowseFilter,
    genres: List<String>,
    chooseGenre: (String?) -> Unit,
    down: FocusRequester,
    scrolled: () -> Int,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit,
) {
    val choices = remember(genres) { listOf(null) + genres }
    val parts = rememberParts()

    Row(modifier.header(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        with(parts) {
            LazyRow(
                Modifier.weight(1f).scrollsAway(scrolled).parts(),
                contentPadding = PaddingValues(start = 48.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(choices) { index, genre ->
                    val text = genre ?: stringResource(Shared.string.browse_all)
                    Chip(text, { chooseGenre(genre) }, on = genre == browsing.genre, 26.dp, Modifier.part(index).leadsTo(down))
                }
            }
        }
        end()
    }
}

/** The name of a list that has a page of its own, and how long it is. [end] is at the right of them */
@Composable
fun SeeAllHeader(title: String, count: String?, scrolled: () -> Int, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    Row(modifier.header(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).scrollsAway(scrolled).padding(start = 48.dp), Arrangement.spacedBy(10.dp)) {
            Label(title, TextStyles.ListTitle, Colors.Text, maxLines = 1, modifier = Modifier.alignByBaseline().semantics { heading() })
            if (count != null) Label(count, TextStyles.Facts, Colors.Detail, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        end()
    }
}

/** A problem that came while the posters are there. It takes the place of the order, and stays when the rest of the header leaves */
@Composable
fun HeaderNotice(error: CoreException, posters: FocusRequester, tryAgain: () -> Unit, signIn: () -> Unit, modifier: Modifier = Modifier) =
    Notice(error, posters, tryAgain, signIn, modifier.padding(end = 48.dp).wrapContentHeight(unbounded = true))

/** What the posters are sorted by, where nothing changes it */
@Composable
fun SortLabel(text: String, modifier: Modifier = Modifier) =
    Row(modifier.padding(end = 48.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Sorted(text, Colors.Secondary) }

/** Goes on to the next order each time. The design has no menu for it on a TV */
@Composable
fun SortButton(text: String, press: () -> Unit, modifier: Modifier = Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val color = if (focused) Colors.Focus else Colors.Secondary

    Row(
        modifier
            .padding(end = 38.dp)
            .height(26.dp)
            .drawBehind { if (focused) outline(Colors.Focus, 1.5.dp) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(horizontal = 10.dp),
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Sorted(text, color)
    }
}

@Composable
private fun Sorted(text: String, color: Color) {
    Icon(Shared.drawable.ic_sort, color)
    Label(text, TextStyles.Status, color, maxLines = 1)
}
