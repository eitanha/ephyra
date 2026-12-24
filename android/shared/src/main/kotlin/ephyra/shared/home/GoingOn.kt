package ephyra.shared.home

import ephyra.core.Item

/**
 * What to go on with: each movie that was started, and one episode of each series. The last watched comes first.
 *
 * The server does not say when the series of a [next] episode was watched, so the order is that of the [history]. It also picks the
 * episode of a series: the one watched last when that was only [started], and otherwise the next one.
 */
internal fun goingOn(started: List<Item>, next: List<Item>, history: List<Item>): List<Item> {
    val startedById = started.associateBy { it.id }
    val nextInSeries = next.associateBy { it.seriesId }
    val inOrder = history.mapNotNull { startedById[it.id] ?: nextInSeries[it.seriesId] }

    // What was watched longer ago than the history goes back comes last
    return (inOrder + started + next).distinctBy { it.seriesId ?: it.id }
}
