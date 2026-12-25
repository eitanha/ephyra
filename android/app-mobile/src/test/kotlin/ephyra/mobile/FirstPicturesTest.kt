package ephyra.mobile

import android.content.ContextWrapper
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ephyra.core.Details
import ephyra.core.Image
import ephyra.core.ImageKind
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Person
import ephyra.core.Sort
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sizes
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.Episodes
import ephyra.shared.home.Featured
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.shared.look.HeadAndShoulders
import ephyra.shared.look.request
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sizes are those of the design */
class FirstPicturesTest {
    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }
    private val density = Density(2f)
    private val phone = pictures(DpSize(412.dp, 914.dp))
    private val tablet = pictures(DpSize(800.dp, 1280.dp))

    private val movies = List(30) { item("movie $it", year = (2030 - it).toUInt()) }
    private val harbor = item("harbor", Kind.SERIES)
    private val home = Home(
        Featured(harbor, harbor),
        listOf(HomeRow(RowTitle.ContinueWatching, movies), HomeRow(RowTitle.Added(Kind.MOVIE), movies)),
    )

    @Test
    fun `Home on a phone has the wide cards of its first row`() =
        assertEquals(movies.take(2).map { request(it.backdrop, 240.dp, 135.dp) }, phone.home(home).pictures.drop(1))

    @Test
    fun `Home on a tablet has the posters of the second row too`() {
        val wide = movies.take(3).map { request(it.backdrop, 276.dp, 155.25.dp) }
        val posters = movies.take(5).map { request(it.poster, 160.dp, 240.dp) }

        assertEquals(wide + posters, tablet.home(home).pictures.drop(1))
    }

    @Test
    fun `Home on a phone on its side has only Featured`() =
        assertEquals(1, pictures(DpSize(914.dp, 412.dp)).home(home).pictures.size)

    @Test
    fun `Details on a tablet has two sections, and people are cut to head and shoulders`() {
        val people = List(9) { Person(name = "$it", role = null, jobs = emptyList(), picture = picture("person $it", ImageKind.Poster)) }
        val page = DetailsPage(details(harbor, people), null, Episodes.None, similar = movies)
        val heads = people.take(6).map { context.request(it.picture!!, DpSize(128.dp, 128.dp), density, change = HeadAndShoulders) }

        assertEquals(movies.take(5).map { request(it.poster, 160.dp, 240.dp) } + heads, tablet.details(page).pictures.drop(1))
        assertEquals(true, tablet.details(page).all)
    }

    @Test
    fun `Details waits for episodes that are not known`() {
        val page = DetailsPage(details(harbor), null, Episodes(listOf(item("season", Kind.SEASON)), null, items = null), similar = movies)

        assertEquals(false, phone.details(page).all)
        assertEquals(1, phone.details(page).pictures.size)
    }

    @Test
    fun `a list has the posters of the lines on the screen`() {
        val width = (412.dp - 32.dp - 24.dp) / 3

        assertEquals(movies.take(9).map { request(it.poster, width, width * 1.5f) }, phone.browse(movies, Sort.NAME).pictures)
        assertEquals(12, phone.seeAll(movies).pictures.size) // Its bar is lower
    }

    @Test
    fun `by year, a line can have a single poster`() = assertEquals(3, phone.browse(movies, Sort.YEAR).pictures.size)

    private fun request(image: Image?, width: Dp, height: Dp) = context.request(image!!, DpSize(width, height), density)

    private fun pictures(window: DpSize): FirstPictures {
        val sizes = sizes(window.isWide)
        return FirstPictures(context, density, window, sizes, PaddingValues(sizes.edge, 40.dp, sizes.edge, 24.dp), LayoutDirection.Ltr)
    }
}

private fun picture(of: String, kind: ImageKind) = Image(server = "home", of = of, kind = kind, tag = "t")

private fun item(id: String, kind: Kind = Kind.MOVIE, year: UInt? = null) = Item(
    id = id, kind = kind, name = id, overview = null, year = year, lastYear = null, rating = null, genres = emptyList(), seasons = null,
    lengthMs = null, poster = picture(id, ImageKind.Poster), backdrop = picture(id, ImageKind.Backdrop), logo = null, series = null,
    seriesId = null, seasonId = null, season = null, episode = null, watched = false, unwatched = null, favorite = false, positionMs = 0UL,
)

private fun details(of: Item, people: List<Person> = emptyList()) = Details(
    item = of, score = null, critics = null, released = null, added = null, airing = null, episodes = null, studios = emptyList(),
    tags = emptyList(), people = people, chapters = emptyList(), extras = emptyList(), versions = emptyList(),
)

