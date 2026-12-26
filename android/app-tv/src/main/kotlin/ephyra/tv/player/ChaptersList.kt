package ephyra.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ephyra.core.Chapter
import ephyra.shared.R as Shared
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.features.player.currentIndex
import ephyra.shared.features.player.progress
import ephyra.shared.ui.format.formatTimestamp
import ephyra.shared.ui.format.joinParts
import ephyra.tv.components.CardContent
import ephyra.tv.components.CardRow
import ephyra.tv.ui.Remote
import ephyra.tv.ui.startFocus

/** The chapters of a movie. The remote starts on the one that plays, at [positionMs] */
@Composable
fun ChaptersList(now: NowPlaying, positionMs: Long, lengthMs: Long, remote: Remote, playFrom: (Long) -> Unit) {
    val chapters = now.chapters
    val current = chapters.currentIndex(positionMs)
    val playing = stringResource(Shared.string.player_playing)
    val cards = remember(chapters, current, playing) {
        chapters.mapIndexed { index, chapter ->
            if (index != current) return@mapIndexed card(chapter)
            card(chapter, playing, chapters.progress(index, positionMs, lengthMs))
        }
    }

    SheetHeader(stringResource(Shared.string.details_chapters), now.item.name)
    CardRow(cards, SheetCard, remote, { playFrom(chapters[it].startMs.toLong()) }, Modifier.startFocus(), current, SheetMargin)
}

private fun card(chapter: Chapter, playing: String? = null, progress: Float = 0f) = CardContent(
    "${chapter.startMs}",
    chapter.name,
    joinParts(playing, formatTimestamp(chapter.startMs.toLong(), withHours = true)),
    chapter.image,
    progress = progress,
    current = playing != null,
)
