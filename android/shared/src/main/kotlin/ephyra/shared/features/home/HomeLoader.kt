package ephyra.shared.features.home

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.UiState
import ephyra.shared.features.filter
import ephyra.shared.features.flatMapValue
import ephyra.shared.features.toUiStates
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** How many items a row has at most. Provisional */
private const val MAX_ITEMS = 20

/** How far back Home looks for the order of what to go on with. Provisional */
private const val MAX_HISTORY = 50

/** Puts Home together from the library. It is ready once every row has an answer, so no row pushes another down later */
class HomeLoader(private val library: Library, private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    /** When the server fails, Home is there with what is stored */
    fun home(): Flow<UiState<Home>> = fixedRows().flatMapValue { fixedRows ->
        genreRows(fixedRows).map { genreRows -> UiState(fixedRows + genreRows.value.orEmpty(), genreRows.error) }
    }.map { (rows, error) ->
        val shown = rows.orEmpty().filter { it.items.isNotEmpty() }
        UiState(Home(shown.firstOrNull()?.featured(), shown).takeIf { shown.isNotEmpty() || error == null }, error)
    }.flowOn(dispatcher)

    /** The rows that every Home has. The others follow from them */
    private fun fixedRows() = combineRows(listOf(continueWatching(), recentlyAdded(Kind.MOVIE), recentlyAdded(Kind.SERIES)))

    private fun continueWatching(): Flow<UiState<HomeRow>> = continueWatchingItems().flatMapValue { items ->
        titles(items).map { titles -> UiState(HomeRow(HomeRowType.ContinueWatching, items, titles.value.orEmpty()), titles.error) }
    }

    private fun continueWatchingItems(): Flow<UiState<List<Item>>> = combine(
        load(Query.ContinueWatching, MAX_ITEMS),
        load(Query.NextUp(seriesId = null), MAX_ITEMS),
        load(Query.History, MAX_HISTORY),
    ) { started, nextUp, history ->
        val items = mergeContinueWatching(started.value.orEmpty(), nextUp.value.orEmpty(), history.value.orEmpty()).take(MAX_ITEMS)
        UiState(items, started.error ?: nextUp.error ?: history.error)
    }

    /** The movies and series that these belong to, in the same order. An episode knows too little about its series */
    private fun titles(items: List<Item>): Flow<UiState<List<Item>>> {
        val ids = items.mapNotNull { it.seriesId }.distinct()
        if (ids.isEmpty()) return flowOf(UiState(items))

        val series = Query.Items(Filter(ids = ids, kinds = listOf(Kind.SERIES), sort = Sort.NAME))
        return load(series, ids.size).map { found ->
            val byId = found.value.orEmpty().associateBy { it.id }
            UiState(items.map { byId[it.seriesId] ?: it }, found.error)
        }
    }

    private fun genreRows(fixedRows: List<HomeRow>): Flow<UiState<List<HomeRow>>> {
        val (continueWatching, movies, series) = fixedRows
        val rows = selectGenres(continueWatching.titles.distinct(), movies.items + series.items).map(::row)
        return if (rows.isEmpty()) flowOf(UiState(emptyList())) else combineRows(rows)
    }

    private fun combineRows(rows: List<Flow<UiState<HomeRow>>>): Flow<UiState<List<HomeRow>>> = combine(rows) { states ->
        UiState(states.mapNotNull { it.value }, states.firstNotNullOfOrNull { it.error })
    }

    private fun recentlyAdded(kind: Kind) = row(HomeRowType.RecentlyAdded(kind))

    private fun row(type: HomeRowType.ByKind): Flow<UiState<HomeRow>> = load(Query.Items(type.filter()), MAX_ITEMS).map {
        val items = it.value.orEmpty()
        UiState(HomeRow(type, items, hasMore = items.size == MAX_ITEMS), it.error)
    }

    /** It does not fail: the last answer stays, or none, so that the other rows can still show */
    private fun load(query: Query, limit: Int): Flow<UiState<List<Item>>> = library.items(query, limit).toUiStates()

    private fun HomeRow.featured() = Featured(titles.first(), items.first())
}
