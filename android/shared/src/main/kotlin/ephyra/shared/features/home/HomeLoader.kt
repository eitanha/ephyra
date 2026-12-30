package ephyra.shared.features.home

import ephyra.core.CoreException
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.core.flowOnInOrder
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.catchErrors
import ephyra.shared.features.filter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

/** How many items a row has at most. Provisional */
private const val MAX_ITEMS = 20

/** How far back Home looks for the order of what to go on with. Provisional */
private const val MAX_HISTORY = 50

/** Puts Home together from the library. It is ready once every row has an answer, so no row pushes another down later */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeLoader(private val library: Library, private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {

    /** When the server fails, Home is there with what is stored, and then the flow fails too */
    fun home(): Flow<Home> = fixedRows().flatMapLatest { fixedRows ->
        genreRows(fixedRows).map { genreRows -> fixedRows.continueWatching.value.featured() to fixedRows.rows + genreRows }
    }.transform { (featured, rows) ->
        val shown = rows.map { it.value }.filter { it.items.isNotEmpty() }
        val error = rows.firstNotNullOfOrNull { it.error }

        if (shown.isNotEmpty() || error == null) emit(Home(featured ?: shown.firstOrNull()?.featured(), shown))
        if (error != null) throw error
    }.flowOnInOrder(dispatcher)

    /** What is known, and what went wrong with the rest */
    private class Loaded<T>(val value: T, val error: CoreException?)

    /** The rows that every Home has. The others follow from them */
    private class FixedRows(val continueWatching: Loaded<HomeRow>, movies: Loaded<HomeRow>, series: Loaded<HomeRow>) {
        val rows = listOf(continueWatching, movies, series)
        val added = movies.value.items + series.value.items
    }

    private fun fixedRows() = combine(continueWatching(), recentlyAdded(Kind.MOVIE), recentlyAdded(Kind.SERIES), ::FixedRows)

    private fun continueWatching(): Flow<Loaded<HomeRow>> = continueWatchingItems().flatMapLatest { items ->
        titles(items.value).map { titles ->
            Loaded(HomeRow(HomeRowType.ContinueWatching, items.value, titles.value), items.error ?: titles.error)
        }
    }

    private fun continueWatchingItems(): Flow<Loaded<List<Item>>> = combine(
        load(Query.ContinueWatching, MAX_ITEMS),
        load(Query.NextUp(seriesId = null), MAX_ITEMS),
        load(Query.History, MAX_HISTORY),
    ) { started, nextUp, history ->
        val items = mergeContinueWatching(started.value, nextUp.value, history.value).take(MAX_ITEMS)
        Loaded(items, started.error ?: nextUp.error ?: history.error)
    }

    /** The movies and series that these belong to, in the same order. An episode knows too little about its series */
    private fun titles(items: List<Item>): Flow<Loaded<List<Item>>> {
        val ids = items.mapNotNull { it.seriesId }.distinct()
        if (ids.isEmpty()) return flowOf(Loaded(items, error = null))

        val series = Query.Items(Filter(ids = ids, kinds = listOf(Kind.SERIES), sort = Sort.NAME))
        return load(series, ids.size).map { found ->
            val byId = found.value.associateBy { it.id }
            Loaded(items.map { byId[it.seriesId] ?: it }, found.error)
        }
    }

    private fun genreRows(fixedRows: FixedRows): Flow<List<Loaded<HomeRow>>> {
        val rows = selectGenres(fixedRows.continueWatching.value.titles.distinct(), fixedRows.added).map(::row)
        return if (rows.isEmpty()) flowOf(emptyList()) else combine(rows) { it.toList() }
    }

    private fun recentlyAdded(kind: Kind) = row(HomeRowType.RecentlyAdded(kind))

    private fun row(type: HomeRowType.ByKind): Flow<Loaded<HomeRow>> = load(Query.Items(type.filter()), MAX_ITEMS).map {
        Loaded(HomeRow(type, it.value, hasMore = it.value.size == MAX_ITEMS), it.error)
    }

    /** It does not fail: the last answer stays, or an empty one, so that the other rows can still show */
    private fun load(query: Query, limit: Int): Flow<Loaded<List<Item>>> =
        library.items(query, limit).catchErrors().map { Loaded(it.value.orEmpty(), it.error) }

    private fun HomeRow.featured() = if (items.isEmpty()) null else Featured(titles.first(), items.first())
}
