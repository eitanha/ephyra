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
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sizes
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.details.DetailsPage
import ephyra.shared.features.home.Featured
import ephyra.shared.features.home.Home
import ephyra.shared.features.home.HomeRow
import ephyra.shared.images.imageRequest
import java.time.Duration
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
        listOf(HomeRow(HomeRowType.ContinueWatching, movies), HomeRow(HomeRowType.RecentlyAdded(Kind.MOVIE), movies)),
    )

    @Test
    fun `Home on a phone has the wide cards of its first row`() =
        assertEquals(movies.take(2).map { request(it.backdrop, 240.dp, 135.dp) }, phone.home(home).requests.drop(1))

    @Test
    fun `Home on a tablet has the posters of the second row too`() {
        val wide = movies.take(3).map { request(it.backdrop, 276.dp, 155.25.dp) }
        val posters = movies.take(5).map { request(it.poster, 160.dp, 240.dp) }

        assertEquals(wide + posters, tablet.home(home).requests.drop(1))
    }

    @Test
    fun `Home on a phone on its side has only Featured`() =
        assertEquals(1, pictures(DpSize(914.dp, 412.dp)).home(home).requests.size)

    @Test
    fun `Details does not wait for its sections`() {
        val page = DetailsPage(details(harbor), null, SeasonEpisodes.Empty, similar = null)

        assertEquals(1, tablet.details(page).requests.size)
        assertEquals(tablet.details(page).requests, tablet.details(page.copy(similar = movies)).requests)
    }

    @Test
    fun `a list has the posters of the lines on the screen`() {
        val width = (412.dp - 32.dp - 24.dp) / 3

        assertEquals(movies.take(9).map { request(it.poster, width, width * 1.5f) }, phone.browse(movies, Sort.NAME).requests)
        assertEquals(12, phone.seeAll(movies).requests.size) // Its bar is lower
    }

    @Test
    fun `by year, a line can have a single poster`() = assertEquals(3, phone.browse(movies, Sort.YEAR).requests.size)

    private fun request(image: Image?, width: Dp, height: Dp) = context.imageRequest(image!!, DpSize(width, height), density)

    private fun pictures(window: DpSize): FirstPictures {
        val sizes = sizes(window.isWide)
        return FirstPictures(context, density, window, sizes, PaddingValues(sizes.edge, 40.dp, sizes.edge, 24.dp), LayoutDirection.Ltr)
    }
}

private fun picture(id: String) = Image(serverId = "home", id = id)

private fun item(id: String, kind: Kind = Kind.MOVIE, year: UInt? = null) = Item(
    id = id, kind = kind, name = id, overview = null, year = year, lastYear = null, rating = null, genres = emptyList(), seasonCount = null,
    duration = null, poster = picture("$id poster"), backdrop = picture("$id backdrop"), logo = null, seriesName = null,
    seriesId = null, seasonId = null, seasonNumber = null, episodeNumber = null, watched = false, unwatchedCount = null, favorite = false, position = Duration.ZERO,
)

private fun details(of: Item) = Details(
    item = of, score = null, criticScore = null, releaseDate = null, addedDate = null, airing = null, episodeCount = null, studios = emptyList(),
    tags = emptyList(), people = emptyList(), chapters = emptyList(), extras = emptyList(), versions = emptyList(),
)

