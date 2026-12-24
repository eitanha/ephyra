package ephyra.tv.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.PlaybackSelection
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.look.Cropped
import ephyra.shared.look.Shade
import ephyra.shared.player.Choice
import ephyra.shared.texts.DetailsTexts
import ephyra.tv.components.Backdrop
import ephyra.tv.components.Page
import ephyra.tv.ui.startFocus

/** What the user chooses on the page, before they play it */
class DetailsChoices(
    val season: (ItemId) -> Unit,
    val version: (String) -> Unit,
    val select: (PlaybackSelection) -> Unit,
    val mark: (Mark) -> Unit,
)

@Composable
fun DetailsScreen(
    viewModel: DetailsViewModel,
    play: (Choice) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.page.collectAsStateWithLifecycle()
    val choose = remember(viewModel) {
        DetailsChoices(viewModel::chooseSeason, viewModel::chooseVersion, viewModel::select, viewModel::mark)
    }

    Page(state, viewModel::tryAgain, signIn, loading = { DetailsShapes() }) { page ->
        DetailsContent(page, choose, play, open, openInSeries, Modifier.startFocus())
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

/** Where the first section starts. Episodes show more of themselves than another section does */
private fun Item.topHeight() = if (kind == Kind.MOVIE) 491.dp else 388.dp

private fun Item.shades() = if (kind == Kind.MOVIE) MovieShades else SeriesShades

/** Dark at the left, for the text, and at the bottom, for the first section */
private val MovieShades = Cropped(
    "backdrop of a movie",
    Shade(across = true, 0f to .95f, .3f to .7f, .6f to 0f),
    Shade(across = false, 0f to .6f, .18f to 0f, .62f to 0f, .9f to .85f, 1f to 1f),
)
private val SeriesShades = Cropped(
    "backdrop of a series",
    Shade(across = true, 0f to .95f, .34f to .78f, .66f to 0f),
    Shade(across = false, 0f to .6f, .18f to 0f, .48f to 0f, .76f to .88f, 1f to 1f),
)
