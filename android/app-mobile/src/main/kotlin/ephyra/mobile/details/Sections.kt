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
import ephyra.shared.texts.DetailsTexts

@Composable
fun SimilarSection(similar: List<Item>, open: (ItemId) -> Unit) =
    CardRow(stringResource(Shared.string.details_similar), similar) { PosterCard(it.poster, it.name, it.year?.toString(), { open(it.id) }) }

/** Each plays from its start */
@Composable
fun ChaptersSection(chapters: List<Chapter>, texts: DetailsTexts, play: (ULong) -> Unit) =
    CardRow(stringResource(Shared.string.details_chapters), chapters) {
        WideCard(it.picture, it.name, texts.time(it), { play(it.startMs) }, sizes().chapterCard)
    }

@Composable
fun CastSection(people: List<Person>, texts: DetailsTexts) =
    CardRow(stringResource(Shared.string.details_cast), people) { PersonCard(it, texts.role(it)) }

@Composable
fun ExtrasSection(extras: List<Extra>, texts: DetailsTexts, play: (ItemId) -> Unit) =
    CardRow(stringResource(Shared.string.details_extras), extras) {
        WideCard(it.picture, it.name, texts.extra(it), { play(it.id) }, sizes().largeCard) { PlaySign() }
    }
