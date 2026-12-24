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

/** How far back Home looks for the order of what to go on with. Provisional */
private const val HISTORY = 50

/** Puts Home together from the library. It is ready once every row has an answer, so no row pushes another down later */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeSource(private val library: Library, private val background: CoroutineDispatcher = Dispatchers.Default) {

    /** When the server fails, Home is there with what is stored, and then the flow fails too */
    fun home(): Flow<Home> = combine(watching(), added(Kind.MOVIE), added(Kind.SERIES), ::Top).flatMapLatest { top ->
        genres(top).map { genres -> top.watching.featured to top.rows + genres }
    }.transform { (featured, rows) ->
        val shown = rows.map { it.value }.filter { it.items.isNotEmpty() }
        val error = rows.firstNotNullOfOrNull { it.error }

        if (shown.isNotEmpty() || error == null) emit(Home(featured ?: shown.firstOrNull()?.featured(), shown))
        if (error != null) throw error
    }.flowOn(background)

    /** What is known, and what went wrong with the rest */
    private class Known<T>(val value: T, val error: CoreException?)

    /** What the user is watching, and the movies and series that it belongs to */
    private class Watching(val row: Known<HomeRow>, val titles: List<Item>) {
        val featured = row.value.items.firstOrNull()?.let { Featured(titles.first(), it) }
    }

    /** The rows that every Home has. The others follow from them */
    private class Top(val watching: Watching, movies: Known<HomeRow>, series: Known<HomeRow>) {
        val rows = listOf(watching.row, movies, series)
        val new = movies.value.items + series.value.items
    }

    private fun watching(): Flow<Watching> = goingOn().flatMapLatest { items ->
        titles(items.value).map { titles ->
            Watching(Known(HomeRow(RowTitle.ContinueWatching, items.value), items.error ?: titles.error), titles.value)
        }
    }

    private fun goingOn(): Flow<Known<List<Item>>> = combine(
        known(Query.ContinueWatching, LENGTH),
        known(Query.NextUp(series = null), LENGTH),
        known(Query.History, HISTORY),
    ) { started, next, history ->
        Known(goingOn(started.value, next.value, history.value).take(LENGTH), started.error ?: next.error ?: history.error)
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

    private fun genres(top: Top): Flow<List<Known<HomeRow>>> {
        val rows = genreRows(top.watching.titles, top.new).map(::row)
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
