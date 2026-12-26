package ephyra.shared.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlin.time.Duration.Companion.seconds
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
        assertEquals(Settings(skipInterval = 10.seconds, isAutoplayEnabled = true), store.settings.first())

        store.update { it.copy(skipInterval = 30.seconds) }
        store.update { it.copy(isAutoplayEnabled = false) }

        assertEquals(Settings(skipInterval = 30.seconds, isAutoplayEnabled = false), store.settings.first())
    }

    private fun store() = SettingsStore(PreferenceDataStoreFactory.create { folder.root.resolve("settings.preferences_pb") })
}
