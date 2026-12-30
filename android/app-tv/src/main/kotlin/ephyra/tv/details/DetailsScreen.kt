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
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.details.DetailsFormatter
import ephyra.shared.features.details.DetailsPage
import ephyra.shared.features.details.DetailsSection
import ephyra.shared.features.details.DetailsViewModel
import ephyra.shared.features.details.sections
import ephyra.tv.components.Backdrop
import ephyra.tv.components.Page
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Shade
import ephyra.tv.ui.startFocus
import kotlin.time.Duration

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
    play: (PlaybackRequest) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.page.collectAsStateWithLifecycle()
    val choose = remember(viewModel) {
        DetailsChoices(viewModel::selectSeason, viewModel::selectVersion, viewModel::select, viewModel::mark)
    }

    Page(state, viewModel::retry, signIn, loading = { DetailsShapes() }) { page ->
        DetailsContent(page, choose, play, open, openInSeries, Modifier.startFocus())
    }
}

/** A movie, a series or an episode: its [Top], and the sections it has something for */
@Composable
fun DetailsContent(
    page: DetailsPage,
    choose: DetailsChoices,
    play: (PlaybackRequest) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val texts = remember(resources) { DetailsFormatter(resources) }
    val cards = remember(texts) { DetailsCards(texts) }
    val item = page.details.item

    fun playFrom(start: Duration?) = play(PlaybackRequest(item.id, page.media?.version?.id, page.media?.selections.orEmpty(), start))

    Sections(
        item.topHeight(),
        sections(page, texts, cards, choose, play, open, openInSeries, ::playFrom),
        modifier,
        behind = { gone -> item.backdrop?.let { Backdrop(it, item.shades(), gone) } },
    ) { row ->
        Top(page, texts, choose, { if (item.kind == Kind.SERIES) page.playItem?.let { play(PlaybackRequest(it.id)) } else playFrom(null) }, openInSeries, row)
    }
}

private fun sections(
    page: DetailsPage,
    texts: DetailsFormatter,
    cards: DetailsCards,
    choose: DetailsChoices,
    play: (PlaybackRequest) -> Unit,
    open: (ItemId) -> Unit,
    openInSeries: (ItemId) -> Unit,
    playFrom: (Duration) -> Unit,
) = page.sections().map { section ->
    Section { remote, row, below ->
        when (section) {
            is DetailsSection.Seasons ->
                EpisodesSection(section, page.details.item, texts, cards, remote, choose.season, openInSeries, row, below)
            is DetailsSection.Similar -> SimilarSection(section.items, cards, remote, open, row(0))
            is DetailsSection.Chapters -> ChaptersSection(section.chapters, cards, remote, playFrom, row(0))
            is DetailsSection.Cast -> CastSection(section.people, cards, remote, row(0))
            is DetailsSection.Extras -> ExtrasSection(section.extras, cards, remote, { play(PlaybackRequest(it.id)) }, row(0))
            DetailsSection.About -> AboutSection(page.details, page.media?.version)
        }
    }
}

/** Where the first section starts. Episodes show more of themselves than another section does */
private fun Item.topHeight() = if (kind == Kind.MOVIE) 491.dp else 388.dp

fun Item.shades() = if (kind == Kind.MOVIE) MovieShades else SeriesShades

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
