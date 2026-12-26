package ephyra.mobile.details

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Person
import ephyra.mobile.components.CardRow
import ephyra.mobile.components.PosterCard
import ephyra.mobile.components.WideCard
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.features.details.DetailsFormatter
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

@Composable
fun SimilarSection(similar: List<Item>, open: (ItemId) -> Unit) =
    CardRow(stringResource(Shared.string.details_similar), similar) { PosterCard(it.poster, it.name, it.year?.toString(), { open(it.id) }) }

/** Each plays from its start */
@Composable
fun ChaptersSection(chapters: List<Chapter>, texts: DetailsFormatter, play: (Duration) -> Unit) =
    CardRow(stringResource(Shared.string.details_chapters), chapters) {
        WideCard(it.image, it.name, texts.startTime(it), { play(it.start.toKotlinDuration()) }, sizes().chapter)
    }

@Composable
fun CastSection(people: List<Person>, texts: DetailsFormatter) =
    CardRow(stringResource(Shared.string.details_cast), people) { PersonCard(it, texts.role(it)) }

@Composable
fun ExtrasSection(extras: List<Extra>, texts: DetailsFormatter, play: (ItemId) -> Unit) =
    CardRow(stringResource(Shared.string.details_extras), extras) {
        WideCard(it.image, it.name, texts.extraDetail(it), { play(it.id) }, sizes().extra) { PlaySign() }
    }
