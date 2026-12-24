package ephyra.tv.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import ephyra.core.Item
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What is behind the logo or the title: the wide backdrop, the tall poster of an item without one, or nothing */
enum class Ground { Backdrop, Poster, Plain }

/** A title in the place of a missing logo. Pictures, because they change their size */
class CardTitle(val narrow: TextPicture, val open: TextPicture)

/** How much of it was watched, from 0 to 1, or null when it was not started. And the text about it, such as what is left */
class Progress(val watched: Float?, val text: TextLayoutResult)

/** What stands under the selected card */
class About(val facts: TextLayoutResult, val overview: TextLayoutResult)

/** What a card of a row stands for */
sealed interface RowCard {
    /** [about] is what the item belongs to, such as the series of an episode */
    data class Of(val item: Item, val about: Item) : RowCard

    /** The last one of a row that has more than it shows */
    data object SeeAll : RowCard
}

/** What a card shows. Each part is drawn once it is ready */
class HomeCardParts(val card: RowCard) {
    private val item = (card as? RowCard.Of)?.item
    val ground = when {
        item?.backdrop != null -> Ground.Backdrop
        item?.poster != null -> Ground.Poster
        else -> Ground.Plain
    }

    var picture by mutableStateOf<ImageBitmap?>(null)
    var logo by mutableStateOf<ImageBitmap?>(null)
    var title by mutableStateOf<CardTitle?>(null)
    var progress by mutableStateOf<Progress?>(null)
    var about by mutableStateOf<About?>(null)

    /** Nothing more will come, also when a picture could not be loaded */
    var done by mutableStateOf(false)
    var job: Job? = null
}

/**
 * Has the pictures and texts of the cards on the screen and a few after them. The rest of the row takes no memory.
 * Cards that were in the row [before] keep what they have.
 */
class RowParts(
    private val row: List<RowCard>,
    private val withProgress: Boolean,
    private val studio: Studio,
    private val scope: CoroutineScope,
    before: RowParts? = null,
) {
    private val ready = mutableStateMapOf<Int, HomeCardParts>()

    init {
        if (before != null) keepFrom(before)
    }

    operator fun get(index: Int) = ready[index]

    /** Has these cards ready, and drops all others */
    fun prepare(cards: IntRange) {
        for (index in ready.keys.filter { it !in cards }) ready.remove(index)?.job?.cancel()
        for (index in cards) if (index !in ready) ready[index] = make(row[index])
    }

    private fun make(card: RowCard) = HomeCardParts(card).also { parts ->
        parts.job = scope.launch { studio.make(parts, withProgress) }
    }

    private fun keepFrom(before: RowParts) {
        val old = before.ready.values.associateBy { it.card }.toMutableMap()

        row.forEachIndexed { index, card -> old.remove(card)?.let { ready[index] = it } }
        old.values.forEach { it.job?.cancel() }
    }
}
