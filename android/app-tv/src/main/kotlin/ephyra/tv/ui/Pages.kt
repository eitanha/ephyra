package ephyra.tv.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/** Shows the last of the open screens. Each visit has its own state and view model, and keeps them until it is closed */
@Composable
fun Pages(open: OpenScreens, screens: EntryProviderScope<NavKey>.() -> Unit) {
    val still = EnterTransition.None togetherWith ExitTransition.None
    val screenOf = entryProvider(builder = screens)

    NavDisplay(
        backStack = open.list,
        onBack = { open.close(open.last) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { still },
        popTransitionSpec = { still },
        predictivePopTransitionSpec = { still },
        entryProvider = { visit ->
            val screen = screenOf(visit.screen)
            NavEntry(visit, contentKey = visit.number) { screen.Content() }
        },
    )
}
