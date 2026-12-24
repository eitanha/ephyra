package ephyra.tv.details

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import ephyra.tv.components.CardLook
import ephyra.tv.components.CardRow
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles

@Composable
fun SimilarSection(similar: List<Item>, cards: DetailsCards, remote: Remote, open: (ItemId) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_similar) {
        CardRow(remember(similar, cards) { similar.map(cards::similar) }, CardLook.Poster, remote, { open(similar[it].id) }, modifier)
    }

/** Each plays from its start */
@Composable
fun ChaptersSection(chapters: List<Chapter>, cards: DetailsCards, remote: Remote, play: (ULong) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_chapters) {
        CardRow(remember(chapters, cards) { chapters.map(cards::chapter) }, DetailsLooks.Chapter, remote, { play(chapters[it].startMs) }, modifier)
    }

@Composable
fun ExtrasSection(extras: List<Extra>, cards: DetailsCards, remote: Remote, play: (Extra) -> Unit, modifier: Modifier = Modifier) =
    RowSection(R.string.details_extras) {
        CardRow(remember(extras, cards) { extras.map(cards::extra) }, DetailsLooks.Extra, remote, { play(extras[it]) }, modifier)
    }

/** OK does nothing yet, since people have no page */
@Composable
fun CastSection(people: List<Person>, cards: DetailsCards, remote: Remote, modifier: Modifier = Modifier) =
    RowSection(R.string.details_cast) {
        val shown = remember(people, cards) { people.mapIndexed { number, person -> cards.person(person, number) } }
        CardRow(shown, DetailsLooks.Person, remote, press = null, modifier)
    }

@Composable
private fun RowSection(@StringRes title: Int, row: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionTitle(stringResource(title), Modifier.padding(start = 48.dp))
    row()
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) =
    Label(title, TextStyles.SectionTitle, Colors.Text, lines = 1, modifier = modifier.semantics { heading() })
