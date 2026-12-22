package app.sakinalauncher.data.muslim

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerTimeStoreTest {

    @Test
    fun aPlaceWithoutAKnownCountryDoesNotGetTheDefaultPlacesCountry() {
        val store = PrayerTimeStore(RuntimeEnvironment.getApplication())
        assertEquals("Saudi Arabia", store.globalCountry)

        store.globalCountry = ""

        assertEquals("", store.globalCountry)
    }
}
