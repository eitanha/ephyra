package ephyra.tv.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.ui.format.joinParts
import ephyra.tv.ui.Place
import ephyra.tv.ui.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One of the layers that take turns showing the cards. Setting the same again draws nothing */
class CardLayer {
    var parts by mutableStateOf<CardParts?>(null, referentialEqualityPolicy())
    var focused by mutableFloatStateOf(0f)

    /** Where the card is on the screen, in pixels */
    var left by mutableIntStateOf(0)
}

/** The cards of a row, and where the remote is in them. Only the cards near the screen take memory */
class CardRowState(
    private val look: CardLook,
    private val place: Place,
    private val sizes: CardRowSizes,
    private val studio: CardStudio,
    private val scope: CoroutineScope,
    remote: Remote,
) {
    private class Ready(val parts: CardParts, val job: Job)

    val layers = List(sizes.layers) { CardLayer() }
    val motion = CardRowMotion(scope, remote, sizes, moved = ::turn)
    private val ready = mutableMapOf<Int, Ready>()
    private var cards = emptyList<CardContent>()

    fun show(cards: List<CardContent>) {
        if (cards == this.cards) return

        this.cards = cards
        motion.show(cards.size, place.startIn(cards.map { it.id }))
        remember()
    }

    /** Left and Right never leave the row */
    fun handle(event: KeyEvent): Boolean {
        val by = when (event.key) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            else -> return false
        }
        if (event.type == KeyEventType.KeyDown) {
            motion.step(by)
            remember()
        }
        return true
    }

    /** The number of the card with the remote. Null while the row has none, also when the remote is here */
    val selected get() = motion.selected.takeIf { it in cards.indices }

    /** What the user reads on that card, for screen readers */
    fun describe(watched: String) =
        selected?.let(cards::get)?.run { joinParts(title, detail, about, watched.takeIf { this.watched }) }.orEmpty()

    private fun remember() {
        selected?.let { place.set(cards[it].id, it) }
    }

    /** Gives every layer what it shows now. It runs in every frame of a movement, so it only sets plain values */
    private fun turn() {
        val first = sizes.firstShown(motion.scroll)
        val shown = first until first + layers.size

        prepare((first - 1).coerceAtLeast(0)..shown.last.coerceAtMost(cards.lastIndex))
        for (index in shown) layers[index % layers.size].let {
            it.parts = ready[index]?.parts
            it.focused = motion.look(index)
            it.left = sizes.left(index, motion.scroll)
        }
    }

    /** Has these cards ready, and drops all others */
    private fun prepare(near: IntRange) {
        ready.entries.removeAll { (index, one) ->
            (index !in near || one.parts.card != cards[index]).also { gone -> if (gone) one.job.cancel() }
        }
        for (index in near) if (index !in ready) ready[index] = make(cards[index])
    }

    private fun make(card: CardContent): Ready {
        val parts = CardParts(card)
        return Ready(parts, scope.launch { studio.make(listOf(parts), look) })
    }
}

/**
 * A row of cards. It is one element that has the focus and draws them itself, as on Home. It opens at the card [first], and later
 * at the one the remote was on. [press] gets the number of a card, and is null when OK does nothing. [about] is how visible the
 * text under the cards is, from 0 to 1. [margin] is free at both ends of the row.
 *
 * The layers take turns showing the cards, so moving along the row composes nothing. A card is only drawn again when it is
 * another one, or when something changes on it.
 */
@Composable
fun CardRow(
    cards: List<CardContent>,
    look: CardLook,
    remote: Remote,
    press: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    first: Int = 0,
    margin: Dp = 48.dp,
    about: () -> Float = { 1f },
) {
    val state = rememberCardRow(look, remote, first, margin)
    val icons = rememberCardIcons()
    val watched = stringResource(Shared.string.details_watched)

    SideEffect { state.show(cards) }

    Box(
        modifier
            .fillMaxWidth()
            .height(look.height(LocalDensity.current))
            .onFocusChanged { if (it.isFocused) state.motion.enter() else state.motion.leave() }
            .onKeyEvent(state::handle)
            .semantics { contentDescription = state.describe(watched) }
            .clickable(null, indication = null) { state.selected?.let { press?.invoke(it) } },
    ) {
        state.layers.forEach { Card(it, look, icons, about) }
    }
}

@Composable
private fun rememberCardRow(look: CardLook, remote: Remote, first: Int, margin: Dp): CardRowState {
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val studio = rememberCardStudio()
    val scope = rememberCoroutineScope()
    val place = rememberSaveable(saver = Place.Saver) { Place(index = first) }

    return remember(look, remote, density, width, margin, studio) {
        CardRowState(look, place, CardRowSizes(density, look, width, margin), studio, scope, remote)
    }
}

@Composable
private fun Card(layer: CardLayer, look: CardLook, icons: CardIcons, about: () -> Float) {
    val size = Modifier.size(look.width, look.height(LocalDensity.current))

    Box(Modifier.graphicsLayer { translationX = layer.left.toFloat() }.then(size)) {
        Spacer(Modifier.fillMaxSize().drawBehind { layer.parts?.let { drawCard(it, look, layer.focused, icons) } })
        if (look.withAbout) Spacer(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = about()
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .drawBehind { drawAbout(layer.parts, look, layer.focused) },
        )
    }
}
