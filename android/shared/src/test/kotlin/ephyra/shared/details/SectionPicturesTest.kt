package ephyra.shared.details

import ephyra.core.Kind
import ephyra.shared.core.details
import ephyra.shared.core.item
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionPicturesTest {
    private val coast = item("coast", Kind.MOVIE)
    private val harbor = item("harbor", Kind.SERIES)
    private val season = item("first", Kind.SEASON, of = harbor)
    private val episodes = List(3) { item("episode $it", Kind.EPISODE, of = harbor, season = season) }

    private val movie = DetailsPage(details(coast), coast, Episodes.None, similar = null)
    private val series = DetailsPage(details(harbor), episodes[2], episodes = null, similar = null)

    @Test
    fun `a movie has none until what is like it is here`() {
        assertEquals(emptyList<SectionPictures>(), movie.sectionPictures())

        val whole = movie.copy(similar = listOf(harbor)).sectionPictures()
        assertEquals(listOf(SectionPictures(SectionKind.Similar, listOf(harbor.poster)), SectionPictures(SectionKind.About)), whole)
    }

    @Test
    fun `a movie that nothing is like goes on with its next section`() =
        assertEquals(listOf(SectionKind.About), movie.copy(similar = emptyList()).kinds())

    @Test
    fun `a series starts with its episodes, before what is like it is here`() {
        assertEquals(emptyList<SectionKind>(), series.kinds())
        assertEquals(emptyList<SectionKind>(), series.copy(episodes = Episodes(listOf(season), season, items = null)).kinds())

        val some = series.copy(episodes = Episodes(listOf(season), season, episodes))
        assertEquals(listOf(SectionPictures(SectionKind.Episodes, episodes.map { it.backdrop }, opensAt = 2)), some.sectionPictures())
        assertEquals(listOf(SectionKind.Episodes, SectionKind.Similar, SectionKind.About), some.copy(similar = listOf(coast)).kinds())
    }

    @Test
    fun `a series without episodes shows what is like it`() =
        assertEquals(listOf(SectionKind.Similar, SectionKind.About), series.copy(episodes = Episodes.None, similar = listOf(coast)).kinds())

    private fun DetailsPage.kinds() = sectionPictures().map { it.kind }
}
