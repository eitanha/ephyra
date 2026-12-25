package ephyra.shared.details

import ephyra.core.Kind
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.details.DetailsSection.About
import ephyra.shared.details.DetailsSection.Seasons
import ephyra.shared.details.DetailsSection.Similar
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailsSectionTest {
    private val coast = item("coast", Kind.MOVIE)
    private val harbor = item("harbor", Kind.SERIES)
    private val season = item("first", Kind.SEASON, of = harbor)
    private val episodes = List(3) { item("episode $it", Kind.EPISODE, of = harbor, season = season) }

    private val movie = DetailsPage(details(coast), coast, Episodes.None, similar = null)
    private val series = DetailsPage(details(harbor), episodes[2], episodes = null, similar = null)

    @Test
    fun `a movie has none until what is like it is here`() {
        assertEquals(emptyList<DetailsSection>(), movie.sections())
        assertEquals(listOf(Similar(listOf(harbor)), About), movie.copy(similar = listOf(harbor)).sections())
    }

    @Test
    fun `a movie that nothing is like goes on with its next section`() =
        assertEquals(listOf(About), movie.copy(similar = emptyList()).sections())

    @Test
    fun `a series starts with its seasons, before what is like it is here`() {
        val some = Episodes(listOf(season), season, episodes)

        assertEquals(emptyList<DetailsSection>(), series.sections())
        assertEquals(listOf(Seasons(some, opensAt = 2)), series.copy(episodes = some).sections())
        assertEquals(listOf(Seasons(some, opensAt = 2), Similar(listOf(coast)), About), series.copy(episodes = some, similar = listOf(coast)).sections())
    }

    @Test
    fun `the pictures of a season are not known before its episodes`() {
        val section = series.copy(episodes = Episodes(listOf(season), season, items = null)).sections().single()

        assertEquals(null, section.pictures)
        assertEquals(0, section.opensAt)
    }

    @Test
    fun `a series without episodes shows what is like it`() =
        assertEquals(listOf(Similar(listOf(coast)), About), series.copy(episodes = Episodes.None, similar = listOf(coast)).sections())
}
