package ephyra.tv.details

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Chapter
import ephyra.core.Extra
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Person
import ephyra.tv.R
import ephyra.tv.components.CardRow
import ephyra.tv.components.PosterCard
import ephyra.tv.components.WideCard
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

@Composable
fun SimilarSection(similar: List<Item>, open: (ItemId) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_similar) {
        CardRow(similar, modifier) { item, card ->
            PosterCard(item, item.year?.toString().orEmpty(), { open(item.id) }, card)
        }
    }

/** Each plays from its start */
@Composable
fun ChaptersSection(chapters: List<Chapter>, texts: DetailsTexts, play: (ULong) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_chapters) {
        CardRow(chapters, modifier) { chapter, card ->
            WideCard(chapter.picture, 160.dp, chapter.name, texts.time(chapter), { play(chapter.startMs) }, card)
        }
    }

@Composable
fun ExtrasSection(extras: List<Extra>, texts: DetailsTexts, play: (Extra) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_extras) {
        CardRow(extras, modifier) { extra, card ->
            WideCard(extra.picture, 200.dp, extra.name, texts.extra(extra), { play(extra) }, card) {
                PlayMark(Modifier.align(Alignment.Center))
            }
        }
    }

@Composable
fun CastSection(people: List<Person>, texts: DetailsTexts, modifier: Modifier = Modifier) = RowSection(R.string.details_cast) {
    CardRow(people, modifier, gap = 8.dp) { person, card -> PersonCard(person, texts.role(person), card) }
}

@Composable
private fun RowSection(@StringRes title: Int, row: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionTitle(stringResource(title), Modifier.padding(start = 48.dp))
    row()
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) =
    Label(title, TextStyles.SectionTitle, Colors.Text, lines = 1, modifier = modifier.semantics { heading() })

/** On the picture of something that plays at once */
@Composable
private fun PlayMark(modifier: Modifier) = Box(
    modifier.size(30.dp).drawBehind {
        drawCircle(Colors.Scrim)
        drawCircle(Colors.ScrimLine, radius = size.minDimension / 2 - .25.dp.toPx(), style = Stroke(.5.dp.toPx()))
    },
    Alignment.Center,
) {
    Icon(R.drawable.ic_play, Colors.Text)
}
