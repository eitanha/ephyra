package ephyra.tv.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.PlaybackTracks
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.player.Choice
import ephyra.tv.components.Backdrop
import ephyra.tv.components.BarPage
import ephyra.tv.components.Page
import ephyra.tv.components.Tab
import ephyra.tv.components.tab
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Shade
import ephyra.tv.ui.startFocus

/** What the user chooses on the page, before they play it */
class DetailsChoices(
    val season: (ItemId) -> Unit,
    val version: (String) -> Unit,
    val tracks: (PlaybackTracks) -> Unit,
    val mark: (Mark) -> Unit,
)

@Composable
fun DetailsScreen(
    viewModel: DetailsViewModel,
    bar: @Composable (Tab?, FocusRequester, Modifier) -> Unit,
    play: (Choice) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.page.collectAsStateWithLifecycle()
    val choose = remember(viewModel) {
        DetailsChoices(viewModel::chooseSeason, viewModel::chooseVersion, viewModel::chooseTracks, viewModel::mark)
    }

    BarPage({ down, modifier -> bar(state.value?.run { details.item.kind.tab() }, down, modifier) }) { inBar ->
        Page(state, viewModel::tryAgain, signIn, loading = { DetailsShapes() }) { page ->
            DetailsContent(page, choose, play, open, openInSeries, Modifier.startFocus(inBar))
        }
    }
}

/** A movie, a series or an episode: its [Top], and the sections it has something for */
@Composable
fun DetailsContent(
    page: DetailsPage,
    choose: DetailsChoices,
    play: (Choice) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val texts = remember(resources) { DetailsTexts(resources) }
    val cards = remember(texts) { DetailsCards(texts) }
    val item = page.details.item

    fun playFrom(startMs: ULong?) = play(Choice(item.id, page.file?.version?.id, page.file?.tracks, startMs))

    Sections(
        item.topHeight(),
        sections(page, texts, cards, choose, play, open, openInSeries, ::playFrom),
        modifier,
        behind = { gone -> item.backdrop?.let { Backdrop(it, item.shades(), gone) } },
    ) { row ->
        Top(page, texts, choose, { if (item.kind == Kind.SERIES) page.play?.let { play(Choice(it.id)) } else playFrom(null) }, openInSeries, row)
    }
}

/** In their order. Nothing shows below a section that is not here yet, so nothing moves away when it comes */
private fun sections(
    page: DetailsPage,
    texts: DetailsTexts,
    cards: DetailsCards,
    choose: DetailsChoices,
    play: (Choice) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    playFrom: (ULong) -> Unit,
): List<Section> = buildList {
    val details = page.details
    val episodes = page.episodes ?: return@buildList
    if (episodes.seasons.isNotEmpty()) {
        add(
            Section { remote, row, below ->
                EpisodesSection(episodes, page.play, details.item, texts, cards, remote, choose.season, openInSeries, row, below)
            },
        )
    }

    val similar = page.similar ?: return@buildList
    if (similar.isNotEmpty()) add(Section { remote, row, _ -> SimilarSection(similar, cards, remote, open, row(0)) })
    if (details.chapters.isNotEmpty()) add(Section { remote, row, _ -> ChaptersSection(details.chapters, cards, remote, playFrom, row(0)) })
    if (details.people.isNotEmpty()) add(Section { remote, row, _ -> CastSection(details.people, cards, remote, row(0)) })
    if (details.extras.isNotEmpty()) add(Section { remote, row, _ -> ExtrasSection(details.extras, cards, remote, { play(Choice(it.id)) }, row(0)) })
    add(Section { _, _, _ -> AboutSection(details, page.file?.version) })
}

/** Where the first section starts. The same for every item of a kind, however long its texts are */
private fun Item.topHeight() = when (kind) {
    Kind.SERIES -> 310.dp
    Kind.EPISODE -> 374.dp
    else -> 386.dp
}

private fun Item.shades() = when (kind) {
    Kind.SERIES -> SeriesShades
    Kind.EPISODE -> EpisodeShades
    else -> MovieShades
}

private val MovieShades = shades("movie", from = .42f, to = .68f)
private val SeriesShades = shades("series", from = .36f, to = .58f)
private val EpisodeShades = shades("episode", from = .4f, to = .64f)

/** Dark at the left, for the text, and at the top and the bottom, for the bar and the first section */
private fun shades(page: String, from: Float, to: Float) = Cropped(
    "backdrop of a $page",
    Shade(across = true, 0f to .95f, .3f to .7f, .6f to 0f),
    Shade(across = false, 0f to .6f, .18f to 0f, from to 0f, to to .9f, 1f to 1f),
)
