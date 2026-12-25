package ephyra.tv

import android.content.ContextWrapper
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.size.Size
import ephyra.core.Details
import ephyra.core.Image
import ephyra.core.ImageKind
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.details.DetailsPage
import ephyra.shared.details.Episodes
import ephyra.shared.home.Featured
import ephyra.shared.home.Home
import ephyra.shared.home.HomeRow
import ephyra.shared.home.RowTitle
import ephyra.shared.look.request
import ephyra.tv.components.CardLook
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
        val home = pictures.home(Home(Featured(harbor, harbor), listOf(HomeRow(RowTitle.Added(Kind.MOVIE), movies), HomeRow(RowTitle.Added(Kind.SERIES), movies))))

        val cards = home.pictures.drop(1)
        assertEquals(9, cards.size)
        assertEquals(listOf(Size(672, 378)), runBlocking { cards.map { it.sizeResolver.size() } }.distinct())
    }

    @Test
    fun `Details does not wait for its sections`() {
        val page = DetailsPage(details(harbor), null, Episodes.None, similar = null)

        assertEquals(1, pictures.details(page).pictures.size)
        assertEquals(pictures.details(page).pictures, pictures.details(page.copy(similar = movies)).pictures)
    }

    @Test
    fun `a list has two lines of posters`() =
        assertEquals(movies.take(14).map { expected(it.poster!!, 110.0, 165.0) }, pictures.posters(movies, Sort.NAME).pictures)

    @Test
    fun `by year, a line can have a single poster`() =
        assertEquals(movies.take(2).map { expected(it.poster!!, 110.0, 165.0) }, pictures.posters(movies, Sort.YEAR).pictures)

    private fun expected(image: Image, width: Double, height: Double) =
        context.request(image, DpSize(width.dp, height.dp), density, change = CardLook.Poster.change)
}

private fun picture(of: String, kind: ImageKind) = Image(server = "home", of = of, kind = kind, tag = "t")

private fun item(id: String, kind: Kind = Kind.MOVIE, year: UInt? = null) = Item(
    id = id, kind = kind, name = id, overview = null, year = year, lastYear = null, rating = null, genres = emptyList(), seasons = null,
    lengthMs = null, poster = picture(id, ImageKind.Poster), backdrop = picture(id, ImageKind.Backdrop), logo = null, series = null,
    seriesId = null, seasonId = null, season = null, episode = null, watched = false, unwatched = null, favorite = false, positionMs = 0UL,
)

private fun details(of: Item) = Details(
    item = of, score = null, critics = null, released = null, added = null, airing = null, episodes = null, studios = emptyList(),
    tags = emptyList(), people = emptyList(), chapters = emptyList(), extras = emptyList(), versions = emptyList(),
)

