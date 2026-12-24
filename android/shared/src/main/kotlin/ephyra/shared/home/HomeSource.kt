package ephyra.shared.home

import ephyra.core.CoreException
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transform

/** How many items a row has at most. Provisional */
private const val LENGTH = 20

/** How many genres get a row at most */
private const val GENRES = 5

/** Puts Home together from the library. It is ready once every row has an answer, so no row pushes another down later */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeSource(private val library: Library, private val background: CoroutineDispatcher = Dispatchers.Default) {

    /** When the server fails, Home is there with what is stored, and then the flow fails too */
    fun home(): Flow<Home> = combine(watching(), added(Kind.SERIES), added(Kind.MOVIE)) { watching, series, movies ->
        listOf(watching.row, series, movies) + watching.genres to watching.featured
    }.transform { (rows, featured) ->
        val shown = rows.map { it.value }.filter { it.items.isNotEmpty() }
        val error = rows.firstNotNullOfOrNull { it.error }

        if (shown.isNotEmpty() || error == null) emit(Home(featured ?: shown.firstOrNull()?.featured(), shown))
        if (error != null) throw error
    }.flowOn(background)

    /** What is known, and what went wrong with the rest */
    private class Known<T>(val value: T, val error: CoreException?)

    /** What the user is watching, and the rows that follow from it */
    private class Watching(val row: Known<HomeRow>, val featured: Featured?, val genres: List<Known<HomeRow>>)

    private fun watching(): Flow<Watching> = known(Query.ContinueWatching, LENGTH).flatMapLatest { items ->
        titles(items.value).flatMapLatest { titles ->
            val row = Known(HomeRow(RowTitle.ContinueWatching, items.value), items.error ?: titles.error)
            val featured = items.value.firstOrNull()?.let { Featured(titles.value.first(), it) }
            genres(titles.value).map { Watching(row, featured, it) }
        }
    }

    /** The movies and series that these belong to, in the same order. An episode knows too little about its series */
    private fun titles(items: List<Item>): Flow<Known<List<Item>>> {
        val ids = items.mapNotNull { it.seriesId }.distinct()
        if (ids.isEmpty()) return flowOf(Known(items, error = null))

        val series = Query.Items(Filter(ids = ids, kinds = listOf(Kind.SERIES), sort = Sort.NAME))
        return known(series, ids.size).map { found ->
            val byId = found.value.associateBy { it.id }
            Known(items.map { byId[it.seriesId] ?: it }.distinct(), found.error)
        }
    }

    private fun genres(titles: List<Item>): Flow<List<Known<HomeRow>>> {
        val rows = commonGenres(titles).take(GENRES).map(::row)
        return if (rows.isEmpty()) flowOf(emptyList()) else combine(rows) { it.toList() }
    }

    private fun added(kind: Kind) = row(RowTitle.Added(kind))

    private fun row(title: RowTitle.OfKind): Flow<Known<HomeRow>> = known(Query.Items(title.filter()), LENGTH).map {
        Known(HomeRow(title, it.value, hasMore = it.value.size == LENGTH), it.error)
    }

    /** It does not fail: the last answer stays, or an empty one, so that the other rows can still show */
    private fun known(query: Query, limit: Int): Flow<Known<List<Item>>> = flow {
        var last = emptyList<Item>()
        val answers = library.find(query, limit).onEach { last = it }.map { Known(it, error = null) }

        emitAll(answers.catch { error -> if (error is CoreException) emit(Known(last, error)) else throw error })
    }

    private fun HomeRow.featured() = Featured(items.first(), items.first())
}

/** The most common first. Among equals, the one that was watched last */
internal fun commonGenres(titles: List<Item>): List<RowTitle.Genre> = titles
    .filter { it.kind == Kind.SERIES || it.kind == Kind.MOVIE }
    .flatMap { title -> title.genres.map { RowTitle.Genre(it, title.kind) } }
    .groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }
    .map { it.key }
