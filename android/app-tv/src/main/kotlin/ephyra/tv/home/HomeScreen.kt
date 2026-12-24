package ephyra.tv.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.core.Item
import ephyra.shared.home.Featured
import ephyra.shared.home.Home
import ephyra.shared.home.HomeViewModel
import ephyra.shared.home.RowTitle
import ephyra.tv.R
import ephyra.tv.components.Backdrop
import ephyra.tv.components.BarPage
import ephyra.tv.components.GlassButton
import ephyra.tv.components.Page
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Label
import ephyra.tv.ui.Places
import ephyra.tv.ui.Remote
import ephyra.tv.ui.Shade
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.startFocus

/** Dark at the left, for the text, and at the top and the bottom, for the bar and the cards */
internal val ForText = Cropped(
    "backdrop of Home",
    Shade(across = true, 0f to .95f, .3f to .7f, .6f to 0f),
    Shade(across = false, 0f to .6f, .18f to 0f, .45f to 0f, .72f to .9f, 1f to 1f),
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    bar: @Composable (FocusRequester, Modifier) -> Unit,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (RowTitle) -> Unit,
    signIn: () -> Unit,
) {
    val state by viewModel.home.collectAsStateWithLifecycle()
    val remote = remember { Remote() }

    BarPage(bar, Modifier.onPreviewKeyEvent(remote::watch)) { inBar ->
        Page(state, viewModel::tryAgain, signIn, loading = { HomeShapes() }) { home ->
            when {
                home.rows.isEmpty() -> Empty(viewModel::tryAgain, Modifier.startFocus(inBar))
                else -> HomeContent(home, remote, play, open, seeAll, Modifier.startFocus(inBar))
            }
        }
    }
}

/**
 * Home has a first screen, with Featured and the first row, and under it the other rows. The first screen fades while those come in.
 * [remote] hears every key of the page.
 */
@Composable
fun HomeContent(
    home: Home,
    remote: Remote,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    seeAll: (RowTitle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val texts = remember(resources) { HomeTexts(resources) }
    val places = rememberSaveable(saver = Places.Saver) { Places() }
    val parts = rememberParts()
    val rows = rememberRows(home.rows.drop(1), places, remote, texts)
    val (first, below) = remember { FocusRequester.createRefs() }

    /** How much of the first screen is gone, from 0 to 1. Read only while drawing */
    fun gone() = rows.page.at.coerceAtMost(1f)

    with(parts) {
        Box(modifier.fillMaxSize().parts()) {
            Behind(home, texts, remote, moving = rows.page.selected > 0, ::gone)
            Column(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { if (it.hasFocus) rows.toFirstScreen() }
                    .graphicsLayer {
                        alpha = 1f - gone()
                        translationY = -80.dp.toPx() * gone()
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .padding(top = 74.dp),
            ) {
                home.featured?.let { Featured(it, play, open, Modifier.part(0)) }
                FirstRow(
                    home.rows.first(),
                    places,
                    remote,
                    texts,
                    open,
                    seeAll,
                    Modifier.part(1).focusRequester(first).focusProperties { if (home.rows.size > 1) down = below },
                )
            }
            if (home.rows.size > 1) {
                HomeRows(rows, texts, open, seeAll, Modifier.part(2).focusRequester(below).focusProperties { up = first })
            }
        }
    }
}

/** The backdrop, and what Home rehearses behind it */
@Composable
private fun Behind(home: Home, texts: HomeTexts, remote: Remote, moving: Boolean, gone: () -> Float) {
    val image = home.featured?.about?.backdrop
    var covered by remember { mutableStateOf(image == null) }

    if (!moving) Rehearsal(home, texts, remote) { covered }
    if (image != null) Backdrop(image, ForText, gone, loaded = { covered = true })
    ReportDrawnWhen { covered }
}

@Composable
private fun Empty(tryAgain: () -> Unit, modifier: Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(stringResource(R.string.home_empty), TextStyles.Body, Colors.Label)
        GlassButton(stringResource(R.string.try_again), tryAgain, modifier = modifier)
    }
}
