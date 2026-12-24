package ephyra.shared.player

import ephyra.core.CoreException
import ephyra.core.ItemId
import ephyra.core.MediaVersion
import ephyra.shared.core.Library
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart

/**
 * This [version] of an item, and then what the server says about it now. Playing does not wait for that, but what was stored can
 * be from before the server made its previews. Without an answer it stays as it is.
 */
fun Library.newest(version: MediaVersion, of: ItemId): Flow<MediaVersion> = details(of)
    .mapNotNull { details -> details.versions.find { it.id == version.id } }
    .catch { if (it !is CoreException) throw it }
    .onStart { emit(version) }
    .distinctUntilChanged()
