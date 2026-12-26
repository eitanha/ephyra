package ephyra.tv.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.shared.R as Shared
import ephyra.shared.features.HomeRowType
import ephyra.shared.features.home.Featured
import ephyra.shared.features.home.HomeRow
import ephyra.shared.features.home.HomeViewModel
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.BarPage
import ephyra.tv.components.GlassButton
import ephyra.tv.components.Page
import ephyra.tv.ui.Places
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.leaves
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.startFocus

/** On the picture of Featured */
private val OnFeatured = PaddingValues(top = 76.dp, end = 60.dp)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (HomeRowType) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.home.collectAsStateWithLifecycle()
    val remote = remember { Remote() }

    BarPage(bar, Modifier.onPreviewKeyEvent(remote::watch)) { inBar ->
        Page(state, viewModel::retry, signIn, OnFeatured, loading = { HomeShapes() }) { (featured, rows) ->
            when (featured) {
                null -> Empty(viewModel::retry, Modifier.startFocus(inBar))
                else -> HomeContent(featured, rows, remote, play, open, seeAll, Modifier.startFocus(inBar))
            }
        }
    }
}

/**
 * Home has a first screen with [featured], where the first of the [rows] looks in at the bottom. The first screen scrolls away with
 * them and fades. [remote] hears every key of the page.
 */
@Composable
fun HomeContent(
    featured: Featured,
    rows: List<HomeRow>,
    remote: Remote,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (HomeRowType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val texts = remember(resources) { HomeTexts(resources) }
    val places = rememberSaveable(saver = Places.Saver) { Places() }
    val parts = rememberParts()
    val state = rememberRows(rows, places, remote, texts)
    val (top, below) = remember { FocusRequester.createRefs() }
    var pictureDone by remember { mutableStateOf(false) }
    val ready = pictureDone || featured.title.backdrop == null

    /** How much of the first screen is gone, from 0 to 1. Read only while drawing */
    fun gone() = state.page.at.coerceAtMost(1f)

    ReportDrawnWhen { ready }
    with(parts) {
        Box(modifier.fillMaxSize().parts()) {
            if (ready && state.page.selected == 0) Rehearsal(featured, rows, texts, remote)
            FeaturedPicture(featured.title.backdrop, ::gone, done = { pictureDone = true })
            Featured(
                featured,
                play,
                open,
                Modifier
                    .part(0)
                    .focusRequester(top)
                    .onFocusChanged { if (it.hasFocus) state.toFirstScreen() }
                    .leaves(::gone, up = FirstScreenStep),
                down = below,
            )
            HomeRows(state, texts, open, seeAll, Modifier.part(1).focusRequester(below).focusProperties { up = top })
        }
    }
}

@Composable
private fun Empty(tryAgain: () -> Unit, modifier: Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(stringResource(Shared.string.home_empty), TextStyles.Body, Colors.Label)
        GlassButton(stringResource(Shared.string.try_again), tryAgain, modifier = modifier)
    }
}
