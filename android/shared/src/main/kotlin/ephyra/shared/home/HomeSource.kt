package ephyra.shared.home

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** How many items a row has at most. Provisional */
private const val LENGTH = 50

/** How many genres get a row at most */
private const val GENRES = 5

/** Puts Home together from the library. It is ready once every row has an answer, so no row pushes another down later */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeSource(private val library: Library, private val background: CoroutineDispatcher = Dispatchers.Default) {

    fun home(): Flow<Home> = combine(watching(), added(Kind.SERIES), added(Kind.MOVIE)) { watching, series, movies ->
        val rows = listOf(watching.row, series, movies) + watching.genres
        val shown = rows.filter { it.items.isNotEmpty() }
        Home(watching.featured ?: shown.firstOrNull()?.items?.first()?.let { Featured(it, it) }, shown)
    }.flowOn(background)

    /** What the user is watching, and the rows that follow from it */
    private class Watching(val row: HomeRow, val featured: Featured?, val genres: List<HomeRow>)

    private fun watching(): Flow<Watching> = library.find(Query.ContinueWatching, LENGTH).flatMapLatest { items ->
        titles(items).flatMapLatest { titles ->
            val row = HomeRow(RowTitle.ContinueWatching, items)
            val featured = items.firstOrNull()?.let { Featured(titles.first(), it) }
            genres(titles).map { Watching(row, featured, it) }
        }
    }

    /** The movies and series that these belong to, in the same order. An episode knows too little about its series */
    private fun titles(items: List<Item>): Flow<List<Item>> {
        val ids = items.mapNotNull { it.seriesId }.distinct()
        if (ids.isEmpty()) return flowOf(items)

        val series = Query.Items(Filter(ids = ids, kinds = listOf(Kind.SERIES), sort = Sort.NAME))
        return library.find(series, ids.size).map { found ->
            val byId = found.associateBy { it.id }
            items.map { byId[it.seriesId] ?: it }.distinct()
        }
    }

    private fun genres(titles: List<Item>): Flow<List<HomeRow>> {
        val rows = commonGenres(titles).take(GENRES).map { genre ->
            row(genre, Filter(kinds = listOf(genre.kind), genre = genre.name, sort = Sort.ADDED))
        }
        return if (rows.isEmpty()) flowOf(emptyList()) else combine(rows) { it.toList() }
    }

    private fun added(kind: Kind) = row(RowTitle.Added(kind), Filter(kinds = listOf(kind), sort = Sort.ADDED))

    private fun row(title: RowTitle, filter: Filter): Flow<HomeRow> =
        library.find(Query.Items(filter), LENGTH).map { HomeRow(title, it) }
}

/** The most common first. Among equals, the one that was watched last */
internal fun commonGenres(titles: List<Item>): List<RowTitle.Genre> = titles
    .filter { it.kind == Kind.SERIES || it.kind == Kind.MOVIE }
    .flatMap { title -> title.genres.map { RowTitle.Genre(it, title.kind) } }
    .groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }
    .map { it.key }
