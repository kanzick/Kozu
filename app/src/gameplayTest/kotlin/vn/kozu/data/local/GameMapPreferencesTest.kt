package vn.kozu.data.local

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class GameMapPreferencesTest {
    @Test
    fun sortAndGroupSurviveReopeningAndUpdateIndependently() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = SettingsStore(context)
        store.setGameMapSort("BPM")
        store.setGameMapGroup("ARTIST")
        val reopened = SettingsStore(context)
        assertEquals("BPM" to "ARTIST", reopened.gameMapListPreferences.first())

        reopened.setGameMapSort("DEFAULT")
        assertEquals("DEFAULT" to "ARTIST", store.gameMapListPreferences.first())
        reopened.setGameMapGroup("NONE")
        assertEquals("DEFAULT" to "NONE", store.gameMapListPreferences.first())
    }
}
