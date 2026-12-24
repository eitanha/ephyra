package ephyra.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ephyra.core.Chapter
import ephyra.shared.R as Shared
import ephyra.shared.player.NowPlaying
import ephyra.shared.texts.clock
import ephyra.shared.texts.line
import ephyra.tv.components.CardContent
import ephyra.tv.components.CardRow
import ephyra.tv.ui.Remote
import ephyra.tv.ui.startFocus

/** The chapters of a movie. The remote starts on the one that plays, at [positionMs] */
@Composable
fun ChaptersList(now: NowPlaying, positionMs: Long, lengthMs: Long, remote: Remote, playFrom: (Long) -> Unit) {
    val chapters = now.chapters
    val current = chapters.indexOfLast { it.startMs.toLong() <= positionMs }.coerceAtLeast(0)
    val playing = stringResource(Shared.string.player_playing)
    val cards = remember(chapters, current, playing) {
        chapters.mapIndexed { index, chapter ->
            if (index != current) return@mapIndexed card(chapter)
            card(chapter, playing, progress(positionMs, chapter, chapters.getOrNull(index + 1)?.startMs?.toLong() ?: lengthMs))
        }
    }

    SheetHeader(stringResource(Shared.string.details_chapters), now.item.name)
    CardRow(cards, SheetCard, remote, { playFrom(chapters[it].startMs.toLong()) }, Modifier.startFocus(), current, SheetMargin)
}

private fun card(chapter: Chapter, playing: String? = null, progress: Float = 0f) = CardContent(
    "${chapter.startMs}",
    chapter.name,
    line(playing, clock(chapter.startMs.toLong(), withHours = true)),
    chapter.picture,
    progress = progress,
    current = playing != null,
)

/** How much of a chapter is over, from 0 to 1 */
private fun progress(positionMs: Long, chapter: Chapter, endMs: Long): Float {
    val start = chapter.startMs.toLong()
    return ((positionMs - start).toFloat() / (endMs - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}
