package app.sakinalauncher.data.muslim

import android.content.Context
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Downloading the published schedule, against responses shaped like the real API's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PrayerPublishedScheduleTest {

    private val store = PrayerTimeStore(RuntimeEnvironment.getApplication())
    private val requested = mutableListOf<String>()
    private var online = true
    private val today = ymd("yyyy-MM-dd")
    private val thisMonth = ymd("yyyy-MM")

    private val repository = PrayerTimeRepository(
        kemenagApi = retrofit("https://api.myquran.com/v3/").create(PrayerApi::class.java),
        aladhanApi = retrofit("https://api.aladhan.com/v1/").create(AladhanApi::class.java),
        store = store,
    )

    private fun ymd(pattern: String) = SimpleDateFormat(pattern, Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("Asia/Jakarta") }.format(Date())

    /** Answers like the live API did on 2026-12-22, without a network. */
    private fun retrofit(baseUrl: String): Retrofit {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (!online) throw IOException("offline")
            val path = chain.request().url.encodedPathSegments.drop(1).joinToString("/")
            requested += path
            val body = when {
                path == "sholat/jadwal/solo-id/$thisMonth" -> schedule("KOTA SURAKARTA")
                path.startsWith("sholat/kabkota/cari/") -> SEARCH
                else -> null
            }
            Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body((body ?: NOT_FOUND).toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        return Retrofit.Builder().baseUrl(baseUrl).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build()
    }

    private fun schedule(city: String) = """{"status":true,"message":"success","data":{
        "id":"x","kabko":"$city","prov":"JAWA TENGAH","jadwal":{
        "$thisMonth-01":${times("04:01")},"$today":${times("04:09")}}}}"""

    private fun times(fajr: String) = """{"tanggal":"Selasa, 01/12/2026","imsak":"03:56",
        "subuh":"$fajr","terbit":"05:25","dhuha":"05:54","dzuhur":"11:45","ashar":"15:10",
        "maghrib":"17:58","isya":"19:13"}"""

    private fun PrayerScheduleResult.schedule() = when (this) {
        is PrayerScheduleResult.Fresh -> schedule
        is PrayerScheduleResult.Cached -> schedule
        is PrayerScheduleResult.Error -> error(message)
    }

    private fun PrayerSchedule.fajr() = times.first { it.name == PrayerName.FAJR }.time

    @Test
    fun aMonthIsDownloadedAndEachDayIsKept() = runBlocking {
        val result = repository.selectCity(PrayerCity("solo-id", "KOTA SURAKARTA")).schedule()

        assertEquals(listOf("sholat/jadwal/solo-id/$thisMonth"), requested)
        assertEquals("04:09", result.fajr())
        assertEquals(today, result.dateYmd)
        assertEquals("JAWA TENGAH", result.province)
        assertFalse(result.isComputed)
    }

    @Test
    fun computedDaysGiveWayToThePublishedOnesOnceOnline() = runBlocking {
        online = false
        val offline = repository.selectCity(PrayerCity("solo-id", "KOTA SURAKARTA"))
        assertTrue(offline is PrayerScheduleResult.Fresh)
        assertTrue(offline.schedule().isComputed)

        online = true
        val published = repository.getOrFetchToday().schedule()

        assertFalse(published.isComputed)
        assertEquals("04:09", published.fajr())
        requested.clear()
        assertEquals("04:09", repository.getOrFetchToday().schedule().fajr())
        assertEquals("a published day needs no second download", emptyList<String>(), requested)
    }

    @Test
    fun computedDaysSavedByOlderVersionsAreRecognised() {
        val key = "schedule:kemenag:solo-id:$today"
        val json = """{"city":"KOTA SURAKARTA","source":"%s","provider":"kemenag","dateYmd":"$today",
            "times":[{"name":"FAJR","time":"04:00"}]}"""
        val saved = RuntimeEnvironment.getApplication()
            .getSharedPreferences("app.sakinalauncher.muslim_center", Context.MODE_PRIVATE)

        saved.edit().putString(key, json.format("Kemenag RI (MABIMS)")).commit()
        assertTrue(store.getCachedScheduleForDate("kemenag:solo-id", today)!!.isComputed)

        saved.edit().putString(key, json.format("Bimas Islam Kemenag RI")).commit()
        val reopened = PrayerTimeStore(RuntimeEnvironment.getApplication())
        assertFalse(reopened.getCachedScheduleForDate("kemenag:solo-id", today)!!.isComputed)
    }

    @Test
    fun aDetectedCityIsNotMistakenForOneWithASimilarName() = runBlocking {
        repository.adoptDetectedLocation("Solo", "Indonesia", -7.57, 110.82, "Asia/Jakarta", "ID")

        assertEquals("solo-id", store.cityId)
        assertEquals("KOTA SURAKARTA", store.cityLabel)
    }

    @Test
    fun aDetectedPlaceWithAnUnknownNameUsesTheNearestCity() = runBlocking {
        repository.adoptDetectedLocation("Laweyan", "Indonesia", -7.57, 110.80, "Asia/Jakarta", "ID")

        assertEquals(PrayerProvider.KEMENAG, store.provider)
        assertEquals("KOTA SURAKARTA", store.cityLabel)
    }

    @Test
    fun jakartaTimesAreNotShownUnderAnUnknownCitysName() {
        store.cityLabel = "KAB. SOMEWHERE UNKNOWN"

        assertEquals("KOTA JAKARTA", repository.scheduleFor(System.currentTimeMillis())?.city)
    }

    private companion object {
        const val NOT_FOUND = """{"status":false,"message":"Data tidak ditemukan .."}"""
        const val SEARCH = """{"status":true,"message":"success","data":[
            {"id":"solok-id","lokasi":"KAB. SOLOK"},{"id":"solo-id","lokasi":"KOTA SURAKARTA"}]}"""
    }
}
