package ephyra.shared.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.features.Retry
import ephyra.shared.features.awaitFirst
import ephyra.shared.features.catchErrors
import ephyra.shared.features.stateInKeepingLast
import ephyra.shared.images.InitialImages
import ephyra.shared.images.load
import kotlinx.coroutines.flow.map

/** What Home shows. [initialImages] is what its loading screen waits for */
class HomeViewModel(loader: HomeLoader, private val retry: Retry, initialImages: (Home) -> InitialImages) : ViewModel() {
    val home = loader.home().catchErrors().awaitFirst { it.map(initialImages).load() }.stateInKeepingLast(viewModelScope, retry.requests)

    fun retry() = retry.request()
}
