package ephyra.tv.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/** Shows the last of the open screens. Each keeps its state and its view model until it is closed */
@Composable
fun Pages(open: NavBackStack<NavKey>, screens: EntryProviderScope<NavKey>.() -> Unit) {
    val still = EnterTransition.None togetherWith ExitTransition.None

    NavDisplay(
        backStack = open,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { still },
        popTransitionSpec = { still },
        predictivePopTransitionSpec = { still },
        entryProvider = entryProvider(builder = screens),
    )
}
