package ephyra.shared.features.details

import ephyra.core.Kind
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.details.DetailsSection.About
import ephyra.shared.features.details.DetailsSection.Seasons
import ephyra.shared.features.details.DetailsSection.Similar
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailsSectionTest {
    private val coast = item("coast", Kind.MOVIE)
    private val harbor = item("harbor", Kind.SERIES)
    private val season = item("first", Kind.SEASON, of = harbor)
    private val episodes = List(3) { item("episode $it", Kind.EPISODE, of = harbor, season = season) }

    private val movie = DetailsPage(details(coast), coast, SeasonEpisodes.Empty, similar = null)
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
        val some = SeasonEpisodes(listOf(season), season, episodes)

        assertEquals(emptyList<DetailsSection>(), series.sections())
        assertEquals(listOf(Seasons(some, initialIndex = 2)), series.copy(episodes = some).sections())
        assertEquals(listOf(Seasons(some, initialIndex = 2), Similar(listOf(coast)), About), series.copy(episodes = some, similar = listOf(coast)).sections())
    }

    @Test
    fun `a season opens at its start before its episodes are here`() {
        val some = SeasonEpisodes(listOf(season), season, episodes = null)

        assertEquals(listOf(Seasons(some, initialIndex = 0)), series.copy(episodes = some).sections())
    }

    @Test
    fun `a series without episodes shows what is like it`() =
        assertEquals(listOf(Similar(listOf(coast)), About), series.copy(episodes = SeasonEpisodes.Empty, similar = listOf(coast)).sections())
}
