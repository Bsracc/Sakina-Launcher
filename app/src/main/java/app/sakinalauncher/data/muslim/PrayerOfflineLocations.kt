package app.sakinalauncher.data.muslim

import java.util.Locale

/**
 * Coordinates for the places the launcher can be pinned to, so prayer times can be
 * computed offline even when the user picked a city by name instead of granting
 * location permission.
 *
 * City-level precision is enough: one degree of longitude shifts the schedule by
 * four minutes, so a city centre is within about a minute for the people living there.
 *
 * A name must match in full. Matching part of a name once gave SOLOK (West Sumatra) the
 * times of SOLO (Central Java), and KOTABARU (Kalimantan) those of PEKANBARU (Sumatra).
 */
object PrayerOfflineLocations {

    /** @property label the place as Bimas Islam writes it, e.g. "KAB. BANDUNG". */
    data class Place(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val timeZoneId: String,
        val label: String = name,
    )

    /** Fallback when nothing matches: the national reference point. */
    val JAKARTA = Place("JAKARTA", -6.1751, 106.8650, "Asia/Jakarta", "KOTA JAKARTA")

    private val indonesia: List<Place> by lazy {
        KEMENAG_PLACES.trim().lines().map { line ->
            val (label, latitude, longitude, utcOffset) = line.trim().split('|')
            Place(
                name = label.removePrefix("KOTA ").removePrefix("KAB. "),
                latitude = latitude.toDouble(),
                longitude = longitude.toDouble(),
                timeZoneId = when (utcOffset) {
                    "8" -> "Asia/Makassar"
                    "9" -> "Asia/Jayapura"
                    else -> "Asia/Jakarta"
                },
                label = label,
            )
        }
    }

    private val abroad = listOf(
        Place("MECCA", 21.4225, 39.8262, "Asia/Riyadh"),
        Place("MAKKAH", 21.4225, 39.8262, "Asia/Riyadh"),
        Place("MEDINA", 24.4672, 39.6111, "Asia/Riyadh"),
        Place("MADINAH", 24.4672, 39.6111, "Asia/Riyadh"),
        Place("JEDDAH", 21.4858, 39.1925, "Asia/Riyadh"),
        Place("RIYADH", 24.7136, 46.6753, "Asia/Riyadh"),
        Place("CAIRO", 30.0444, 31.2357, "Africa/Cairo"),
        Place("KUALA LUMPUR", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        Place("SINGAPORE", 1.3521, 103.8198, "Asia/Singapore"),
        Place("ISTANBUL", 41.0082, 28.9784, "Europe/Istanbul"),
        Place("DUBAI", 25.2048, 55.2708, "Asia/Dubai"),
        Place("DOHA", 25.2854, 51.5310, "Asia/Qatar"),
        Place("AMMAN", 31.9454, 35.9284, "Asia/Amman"),
        Place("LONDON", 51.5074, -0.1278, "Europe/London"),
    )

    /** Well-known names that differ from the official one. */
    private val otherNames = mapOf(
        "SOLO" to "KOTA SURAKARTA",
        "PURWOKERTO" to "KAB. BANYUMAS",
        "SEKAYU" to "KAB. MUSI BANYUASIN",
        "TIMIKA" to "KAB. MIMIKA",
        "WAMENA" to "KAB. JAYAWIJAYA",
        "TOBA" to "KAB. TOBA SAMOSIR",
        "PASANGKAYU" to "KAB. MAMUJU UTARA",
        "KEPULAUAN TANIMBAR" to "KAB. MALUKU TENGGARA BARAT",
        "KEPULAUAN YAPEN" to "KAB. YAPEN WAROPEN",
        "POHUWATO" to "KAB. PAHUWATO",
        "PADANGSIDIMPUAN" to "KOTA PADANGSIDEMPUAN",
    )

    /** A place name reduced to letters, with what the label says about it being a city. */
    private data class Key(val name: String, val isCity: Boolean?)

    private val byLabel: Map<Key, Place> by lazy {
        val official = indonesia.associateBy { key(it.label) }
        val aliases = otherNames.map { (name, label) ->
            key(name) to official.getValue(key(label))
        }
        official + aliases + abroad.associateBy { key(it.name) }
    }

    /**
     * The place a label names, or null. Accepts Bimas Islam labels ("KAB. BANDUNG") and
     * what a phone's geocoder returns ("Bandung Regency", "Kota Bandung", "West Bandung
     * Regency"). When the label does not say whether it means the city or the regency
     * around it, the city wins.
     */
    fun match(label: String?): Place? {
        val key = key(label ?: return null)
        if (key.name.isEmpty()) return null
        // One schedule covers all of Jakarta: "Jakarta Selatan", "DKI Jakarta", ...
        if (JAKARTA_WORD.containsMatchIn(label.uppercase(Locale.US))) return JAKARTA
        val candidates = if (key.isCity == null) listOf(true, null, false) else listOf(key.isCity, null)
        return candidates.firstNotNullOfOrNull { byLabel[key.copy(isCity = it)] }
    }

    /** The official place closest to a coordinate that is known to be in Indonesia. */
    fun nearestInIndonesia(latitude: Double, longitude: Double): Place = indonesia.minBy {
        // Indonesia straddles the equator, so a degree is close to the same length both ways.
        val dLat = it.latitude - latitude
        val dLon = it.longitude - longitude
        dLat * dLat + dLon * dLon
    }

    fun isInIndonesia(place: Place): Boolean = place !in abroad

    /** [match] with the national reference point as a last resort. */
    fun matchOrJakarta(label: String?): Place = match(label) ?: JAKARTA

    private fun key(label: String): Key {
        var text = label.uppercase(Locale.US).substringBefore(',').trim()
        var isCity: Boolean? = null
        CITY.find(text)?.let { isCity = true; text = text.removeRange(it.range) }
            ?: REGENCY.find(text)?.let { isCity = false; text = text.removeRange(it.range) }
        text = text.trim()
        // English geocoders put the direction first: "South Tangerang" is TANGERANG SELATAN.
        DIRECTIONS[text.substringBefore(' ')]?.let { direction ->
            if (' ' in text) text = "${text.substringAfter(' ')} $direction"
        }
        return Key(text.replace(NON_LETTERS, ""), isCity)
    }

    /** Anchored on purpose: KOTABARU and KOTAMOBAGU only start with the word for "city". */
    private val CITY = Regex("^KOTA (ADMINISTRASI |ADM\\.? )?| CITY$")
    private val REGENCY = Regex("^KAB(UPATEN|\\.) ?(ADMINISTRASI |ADM\\.? )?| REGENCY$")
    private val JAKARTA_WORD = Regex("\\bJAKARTA\\b")
    private val NON_LETTERS = Regex("[^A-Z]")
    private val DIRECTIONS = mapOf(
        "NORTH" to "UTARA",
        "SOUTH" to "SELATAN",
        "EAST" to "TIMUR",
        "WEST" to "BARAT",
        "CENTRAL" to "TENGAH",
        "SOUTHEAST" to "TENGGARA",
        "SOUTHWEST" to "BARAT DAYA",
    )
}
