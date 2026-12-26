package ephyra.shared.features.home

import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.features.HomeRowType

/** How many genres of each kind get a row at most. Provisional */
private const val MAX_GENRES = 4

/**
 * Which genres get a row: first those of what the user has [watched], and then those of what is [added] in the library, so that there
 * are some for a user who has not watched anything. They take turns: one of movies, one of shows.
 */
internal fun selectGenres(watched: List<Item>, added: List<Item>): List<HomeRowType.Genre> {
    val (movies, shows) = listOf(Kind.MOVIE, Kind.SERIES).map { kind ->
        (mostCommon(watched, kind) + mostCommon(added, kind)).distinct().take(MAX_GENRES)
    }
    return (0 until MAX_GENRES).flatMap { listOfNotNull(movies.getOrNull(it), shows.getOrNull(it)) }
}

/** The most common first. Among equals, the one that comes first in [items] */
private fun mostCommon(items: List<Item>, kind: Kind): List<HomeRowType.Genre> = items
    .filter { it.kind == kind }
    .flatMap { it.genres }
    .groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }
    .map { HomeRowType.Genre(it.key, kind) }
