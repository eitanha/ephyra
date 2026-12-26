package ephyra.shared.features.home

import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.core.item
import ephyra.shared.features.HomeRowType
import org.junit.Assert.assertEquals
import org.junit.Test

class SelectGenresTest {
    @Test
    fun `movies and shows take turns, and the rest of the longer one follows`() {
        val new = listOf(item("a", Kind.MOVIE, "Crime", "Drama", "Western"), item("b", Kind.SERIES, "Crime"))

        assertEquals(listOf("Crime movie", "Crime series", "Drama movie", "Western movie"), rows(new = new))
    }

    @Test
    fun `the most common ones of what was watched come before those of what is new`() {
        val watched = listOf(item("a", Kind.MOVIE, "Crime", "Drama"), item("b", Kind.MOVIE, "Drama"))
        val new = listOf(item("c", Kind.MOVIE, "Comedy", "Crime"), item("d", Kind.MOVIE, "Comedy"))

        assertEquals(listOf("Drama movie", "Crime movie", "Comedy movie"), selectGenres(watched, new).map(::words))
    }

    @Test
    fun `there are at most four of each kind`() {
        val genres = List(9) { "genre $it" }.toTypedArray()

        assertEquals(8, rows(item("a", Kind.MOVIE, *genres), item("b", Kind.SERIES, *genres)).size)
    }

    private fun rows(vararg new: Item) = rows(new.toList())

    private fun rows(new: List<Item>) = selectGenres(watched = emptyList(), new).map(::words)

    private fun words(row: HomeRowType.Genre) = "${row.name} ${row.kind.name.lowercase()}"
}
