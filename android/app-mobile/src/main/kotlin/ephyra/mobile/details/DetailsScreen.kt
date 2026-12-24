package ephyra.mobile.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.PlaybackSelection
import ephyra.mobile.components.IconButton
import ephyra.mobile.components.Page
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.look.Colors
import ephyra.shared.player.Choice
import ephyra.shared.texts.DetailsTexts

/** What the user can do on the page. [openInSeries] is for its series or one of its episodes, and [open] for another title */
class DetailsActions(
    val season: (ItemId) -> Unit,
    val version: (String) -> Unit,
    val select: (PlaybackSelection) -> Unit,
    val mark: (Mark) -> Unit,
    val play: (Choice) -> Unit,
    val open: (ItemId) -> Unit,
    val openInSeries: (ItemId) -> Unit,
)

@Composable
fun DetailsScreen(
    viewModel: DetailsViewModel,
    play: (Choice) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    back: () -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.page.collectAsStateWithLifecycle()
    val actions = with(viewModel) { DetailsActions(::chooseSeason, ::chooseVersion, ::select, ::mark, play, open, openInSeries) }

    val scroll = rememberLazyListState()

    Box {
        Page(state, viewModel::tryAgain, signIn, loading = { DetailsShapes() }) { DetailsContent(it, actions, scroll) }
        UnderStatusBar(scroll)
        RoundBack(back, Modifier.graphicsLayer { translationY = -scroll.scrolled() })
    }
}

/** How far the top of the page has moved up. Any number that is far enough once it is gone */
private fun LazyListState.scrolled() = if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else 10_000f

/** Keeps Android's icons readable when the page scrolls under them, and leaves the picture alone before that */
@Composable
private fun UnderStatusBar(scroll: LazyListState) = Spacer(
    Modifier
        .graphicsLayer { alpha = (scroll.scrolled() / 200.dp.toPx()).coerceAtMost(.9f) }
        .fillMaxWidth()
        .windowInsetsTopHeight(WindowInsets.statusBars)
        .background(Colors.Ground),
)

/** On the picture */
@Composable
private fun RoundBack(back: () -> Unit, modifier: Modifier) = IconButton(
    Shared.drawable.ic_back,
    stringResource(Shared.string.back),
    back,
    modifier
        .safeDrawingPadding()
        .padding(if (isWide()) PaddingValues(24.dp, 16.dp) else PaddingValues(12.dp, 8.dp))
        .background(Colors.Scrim, CircleShape)
        .border(1.dp, Colors.GlassLine, CircleShape),
)

/** A movie, a series or an episode: its [Top], and the sections it has something for */
@Composable
private fun DetailsContent(page: DetailsPage, actions: DetailsActions, scroll: LazyListState) {
    val resources = LocalResources.current
    val texts = remember(resources) { DetailsTexts(resources) }

    LazyColumn(
        Modifier.fillMaxSize(),
        scroll,
        contentPadding = PaddingValues(bottom = pageEdges().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(sizes().section),
    ) {
        item("top") { Top(page, texts, actions) }
        sections(page, texts, actions)
    }
}

/** In their order. Nothing shows below a section that is not here yet, so nothing moves away when it comes */
private fun LazyListScope.sections(page: DetailsPage, texts: DetailsTexts, actions: DetailsActions) {
    val details = page.details
    val episodes = page.episodes ?: return
    if (episodes.seasons.isNotEmpty()) item("episodes") { EpisodesSection(episodes, page.play, details.item, texts, actions) }

    val similar = page.similar ?: return
    if (similar.isNotEmpty()) item("similar") { SimilarSection(similar, actions.open) }
    if (details.chapters.isNotEmpty()) item("chapters") { ChaptersSection(details.chapters, texts) { actions.play(page.choice(it)) } }
    if (details.people.isNotEmpty()) item("cast") { CastSection(details.people, texts) }
    if (details.extras.isNotEmpty()) item("extras") { ExtrasSection(details.extras, texts) { actions.play(Choice(it)) } }
    item("about") { AboutSection(details, page.file?.version) }
}

/** What the page plays: the item with the chosen tracks, or a series' next episode */
fun DetailsPage.choice(startMs: ULong? = null): Choice {
    val next = play?.takeIf { details.item.kind == Kind.SERIES }
    return if (next != null) Choice(next.id) else Choice(details.item.id, file?.version?.id, file?.tracks, startMs)
}
