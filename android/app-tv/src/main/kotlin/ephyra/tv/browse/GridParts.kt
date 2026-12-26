package ephyra.tv.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextLayoutResult
import ephyra.core.Item
import ephyra.shared.features.browse.BrowseFormatter
import ephyra.tv.components.CardContent
import ephyra.tv.components.CardLook
import ephyra.tv.components.CardParts
import ephyra.tv.components.CardStudio
import ephyra.tv.ui.TextStyles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class LineParts(val line: GridLine, val posters: List<CardParts>) {
    var heading by mutableStateOf<TextLayoutResult?>(null)
    var job: Job? = null

    /** Everything that could be loaded is there */
    var done by mutableStateOf(false)
}

/** Has the pictures and texts of the lines near the screen. The rest of the grid takes no memory */
class GridParts(private val studio: CardStudio, private val texts: BrowseFormatter, private val scope: CoroutineScope) {
    private val ready = mutableStateMapOf<Int, LineParts>()

    operator fun get(line: Int) = ready[line]

    private var last: Pair<List<GridLine>, IntRange>? = null

    /** Has these lines ready, and drops all others */
    fun prepare(lines: List<GridLine>, near: IntRange) {
        if (last?.first === lines && last?.second == near) return

        last = lines to near
        val gone = ready.filter { (number, parts) -> number !in near || parts.line != lines.getOrNull(number) }
        for ((number, parts) in gone) {
            parts.job?.cancel()
            ready -= number
        }
        for (number in near) if (number !in ready) ready[number] = make(lines[number])
    }

    private fun make(line: GridLine) = LineParts(line, line.items.map { CardParts(poster(it, texts)) }).also { parts ->
        parts.job = scope.launch {
            parts.heading = studio.heading(line.heading, TextStyles.YearHeading)
            studio.make(parts.posters, CardLook.Poster)
            parts.done = true
        }
    }
}

private fun poster(item: Item, texts: BrowseFormatter) =
    CardContent(item.id, item.name, texts.cardDetail(item), item.poster, unwatched = item.unwatchedCount?.toInt() ?: 0)
