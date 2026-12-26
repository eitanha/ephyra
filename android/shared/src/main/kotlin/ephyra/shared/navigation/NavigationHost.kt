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
 * Shows the page the [navigator] is at. Each entry has its own state and view model, and keeps them until it is closed. The
 * [transition] is how one takes the place of another
 */
@Composable
fun NavigationHost(navigator: Navigator, transition: ContentTransform, pages: EntryProviderScope<NavKey>.() -> Unit) {
    val pageOf = entryProvider(builder = pages)

    NavDisplay(
        backStack = navigator.entries,
        onBack = { navigator.goBack(navigator.current) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { transition },
        popTransitionSpec = { transition },
        predictivePopTransitionSpec = { transition },
        entryProvider = { entry ->
            val page = pageOf(entry.destination)
            NavEntry(entry, contentKey = entry.id) { page.Content() }
        },
    )
}
