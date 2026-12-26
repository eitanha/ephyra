package ephyra.tv

import android.content.ContextWrapper
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.size.Size
import ephyra.core.Details
import ephyra.core.Image
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.details.DetailsPage
import ephyra.shared.features.home.Featured
import ephyra.shared.features.home.Home
import ephyra.shared.features.home.HomeRow
import ephyra.shared.images.imageRequest
import ephyra.tv.components.CardLook
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sizes are those of the design, on a TV of 1920 x 1080 */
class FirstPicturesTest {
    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }
    private val density = Density(2f)
    private val pictures = FirstPictures(context, density, IntSize(1920, 1080))

    private val movies = List(20) { item("movie $it", year = (2020 - it).toUInt()) }
    private val harbor = item("harbor", Kind.SERIES)

    @Test
    fun `Home has the first row's cards that are on the screen, as big as they get`() {
        val home = pictures.home(Home(Featured(harbor, harbor), listOf(HomeRow(HomeRowType.RecentlyAdded(Kind.MOVIE), movies), HomeRow(HomeRowType.RecentlyAdded(Kind.SERIES), movies))))

        val cards = home.requests.drop(1)
        assertEquals(9, cards.size)
        assertEquals(listOf(Size(672, 378)), runBlocking { cards.map { it.sizeResolver.size() } }.distinct())
    }

    @Test
    fun `Details does not wait for its sections`() {
        val page = DetailsPage(details(harbor), null, SeasonEpisodes.Empty, similar = null)

        assertEquals(1, pictures.details(page).requests.size)
        assertEquals(pictures.details(page).requests, pictures.details(page.copy(similar = movies)).requests)
    }

    @Test
    fun `a list has two lines of posters`() =
        assertEquals(movies.take(14).map { expected(it.poster!!, 110.0, 165.0) }, pictures.posters(movies, Sort.NAME).requests)

    @Test
    fun `by year, a line can have a single poster`() =
        assertEquals(movies.take(2).map { expected(it.poster!!, 110.0, 165.0) }, pictures.posters(movies, Sort.YEAR).requests)

    private fun expected(image: Image, width: Double, height: Double) =
        context.imageRequest(image, DpSize(width.dp, height.dp), density, transformation = CardLook.Poster.change)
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

