package app.sakinalauncher.data.muslim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which coordinates a place name gets. A wrong match means wrong prayer times. */
class PrayerOfflineLocationsTest {

    private val officialLabels = KEMENAG_PLACES.trim().lines().map { it.trim().substringBefore('|') }

    private fun labelOf(name: String) = PrayerOfflineLocations.match(name)?.label

    @Test
    fun everyOfficialPlaceMatchesItself() {
        assertEquals(517, officialLabels.toSet().size)
        assertEquals(officialLabels, officialLabels.map { labelOf(it) })
    }

    @Test
    fun everyOfficialPlaceIsInsideIndonesia() {
        officialLabels.map { PrayerOfflineLocations.match(it)!! }.forEach {
            assertTrue(it.toString(), it.latitude in -11.1..6.1 && it.longitude in 95.0..141.1)
        }
    }

    @Test
    fun placesWithSimilarNamesStayApart() {
        assertEquals("KAB. SOLOK", labelOf("KAB. SOLOK"))
        assertEquals("KOTA SURAKARTA", labelOf("SOLO"))
        assertEquals("KAB. BATU BARA", labelOf("KAB. BATU BARA"))
        assertEquals("KAB. KOTABARU", labelOf("Kabupaten Kotabaru"))
        assertEquals("KOTA KOTAMOBAGU", labelOf("Kotamobagu"))
        // The regency reaches far beyond the city it shares its name with.
        assertEquals("KAB. MALANG", labelOf("KAB. MALANG"))
        assertEquals("KOTA MALANG", labelOf("KOTA MALANG"))
    }

    @Test
    fun geocoderNamesAreUnderstood() {
        mapOf(
            "Surabaya" to "KOTA SURABAYA",
            "Kota Bandung" to "KOTA BANDUNG",
            "Bandung City" to "KOTA BANDUNG",
            "Bandung Regency" to "KAB. BANDUNG",
            "Kabupaten Bandung" to "KAB. BANDUNG",
            "West Bandung Regency" to "KAB. BANDUNG BARAT",
            "South Tangerang City" to "KOTA TANGERANG SELATAN",
            "Kota Jakarta Selatan" to "KOTA JAKARTA",
            "South Jakarta City" to "KOTA JAKARTA",
            "Badung Regency" to "KAB. BADUNG",
            "Palangka Raya" to "KOTA PALANGKARAYA",
            "Makkah" to "MAKKAH",
        ).forEach { (name, expected) -> assertEquals(name, expected, labelOf(name)) }
    }

    @Test
    fun anUnknownNameMatchesNothing() {
        listOf("KAB. SOMEWHERE UNKNOWN", "Jawa Timur", "New York", "A", "", null).forEach {
            assertNull("$it", PrayerOfflineLocations.match(it))
        }
    }

    @Test
    fun timeZonesFollowTheProvince() {
        mapOf(
            "KAB. BADUNG" to "Asia/Makassar",
            "KAB. NUNUKAN" to "Asia/Makassar",
            "KOTA PALANGKARAYA" to "Asia/Jakarta",
            "KAB. BOVEN DIGOEL" to "Asia/Jayapura",
        ).forEach { (label, zone) ->
            assertEquals(label, zone, PrayerOfflineLocations.match(label)?.timeZoneId)
        }
    }

    @Test
    fun aCoordinateFindsTheClosestPlace() {
        assertEquals("KOTA DENPASAR", PrayerOfflineLocations.nearestInIndonesia(-8.66, 115.21).label)
    }
}
