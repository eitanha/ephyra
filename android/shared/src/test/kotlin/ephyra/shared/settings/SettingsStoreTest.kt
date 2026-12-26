package ephyra.shared.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `a new app has its own settings, and a change stays`() = runBlocking {
        val store = store()
        assertEquals(Settings(skipSeconds = 10, isAutoplayEnabled = true), store.settings.first())

        store.update { it.copy(skipSeconds = 30) }
        store.update { it.copy(isAutoplayEnabled = false) }

        assertEquals(Settings(skipSeconds = 30, isAutoplayEnabled = false), store.settings.first())
    }

    private fun store() = SettingsStore(PreferenceDataStoreFactory.create { folder.root.resolve("settings.preferences_pb") })
}
