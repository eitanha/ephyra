package ephyra.shared.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/**
 * Shows the last of the open screens. Each visit has its own state and view model, and keeps them until it is closed. [change] is how
 * one takes the place of another
 */
@Composable
fun Pages(open: OpenScreens, change: ContentTransform, screens: EntryProviderScope<NavKey>.() -> Unit) {
    val screenOf = entryProvider(builder = screens)

    NavDisplay(
        backStack = open.list,
        onBack = { open.close(open.last) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { change },
        popTransitionSpec = { change },
        predictivePopTransitionSpec = { change },
        entryProvider = { visit ->
            val screen = screenOf(visit.screen)
            NavEntry(visit, contentKey = visit.number) { screen.Content() }
        },
    )
}
