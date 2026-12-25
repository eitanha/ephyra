package ephyra.shared.details

import ephyra.core.Kind
import ephyra.shared.core.details
import ephyra.shared.core.item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirstSectionTest {
    private val coast = item("coast", Kind.MOVIE)
    private val harbor = item("harbor", Kind.SERIES)
    private val season = item("first", Kind.SEASON, of = harbor)
    private val episodes = List(3) { item("episode $it", Kind.EPISODE, of = harbor, season = season) }

    private val movie = DetailsPage(details(coast), coast, Episodes.None, similar = null)
    private val series = DetailsPage(details(harbor), episodes[2], episodes = null, similar = null)

    @Test
    fun `a movie waits for what is like it`() {
        assertNull(movie.firstSection())
        assertEquals(FirstSection(SectionKind.Similar, listOf(harbor.poster)), movie.copy(similar = listOf(harbor)).firstSection())
    }

    @Test
    fun `a movie that nothing is like goes on with its next section`() =
        assertEquals(FirstSection(SectionKind.About), movie.copy(similar = emptyList()).firstSection())

    @Test
    fun `a series waits for its episodes, and not for what is like it`() {
        assertNull(series.firstSection())
        assertNull(series.copy(episodes = Episodes(listOf(season), season, items = null)).firstSection())

        val first = series.copy(episodes = Episodes(listOf(season), season, episodes)).firstSection()
        assertEquals(FirstSection(SectionKind.Episodes, episodes.map { it.backdrop }, opensAt = 2), first)
    }

    @Test
    fun `a series without episodes shows what is like it`() =
        assertEquals(SectionKind.Similar, series.copy(episodes = Episodes.None, similar = listOf(coast)).firstSection()?.kind)
}
