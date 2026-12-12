package app.timbang.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreTest {
    private lateinit var dir: File
    private lateinit var store: SettingsStore

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        dir = File(ctx.cacheDir, "ds-${System.nanoTime()}").apply { mkdirs() }
        store = SettingsStore(PreferenceDataStoreFactory.create { File(dir, "s.preferences_pb") })
    }

    @After fun tearDown() { dir.deleteRecursively() }

    @Test fun milestonesAreCelebratedOnceAndNotForPastProgress() = runBlocking {
        assertFalse(store.newMilestone("me", 3))   // first look: 3 were already done, no party
        assertFalse(store.newMilestone("me", 3))
        assertTrue(store.newMilestone("me", 4))    // newly reached
        assertFalse(store.newMilestone("me", 4))
        assertFalse(store.newMilestone("me", 3))   // a regain doesn't reset it…
        assertFalse(store.newMilestone("me", 4))   // …so 4 isn't celebrated twice
        assertFalse(store.newMilestone("kid", 1))  // per person
    }

    @Test fun reminderIsOffAtNineByDefault() = runBlocking {
        assertFalse(store.reminderOn.first())
        assertEquals(LocalTime.of(9, 0), store.reminderTime.first())
        store.setReminder(true, LocalTime.of(6, 45))
        assertTrue(store.reminderOn.first())
        assertEquals(LocalTime.of(6, 45), store.reminderTime.first())
    }
}
