package ephyra.shared.home

import ephyra.core.Item
import ephyra.core.Kind

/** How many genres of each kind get a row at most. Provisional */
private const val GENRES = 4

/**
 * Which genres get a row: first those of what the user has [watched], and then those of what is [new] in the library, so that there
 * are some for a user who has not watched anything. They take turns: one of movies, one of shows.
 */
internal fun genreRows(watched: List<Item>, new: List<Item>): List<RowTitle.Genre> {
    val (movies, shows) = listOf(Kind.MOVIE, Kind.SERIES).map { kind ->
        (common(watched, kind) + common(new, kind)).distinct().take(GENRES)
    }
    return (0 until GENRES).flatMap { listOfNotNull(movies.getOrNull(it), shows.getOrNull(it)) }
}

/** The most common first. Among equals, the one that comes first in [titles] */
private fun common(titles: List<Item>, kind: Kind): List<RowTitle.Genre> = titles
    .filter { it.kind == kind }
    .flatMap { it.genres }
    .groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }
    .map { RowTitle.Genre(it.key, kind) }
