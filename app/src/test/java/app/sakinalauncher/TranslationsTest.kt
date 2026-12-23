package app.sakinalauncher

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** MissingTranslation lint is off because other languages are not shipped; these two are. */
class TranslationsTest {

    private val res = File("src/main/res")

    private fun strings(folder: String): Map<String, String> = File(res, folder).listFiles().orEmpty()
        .filter { it.extension == "xml" }
        .flatMap { Regex("""<string name="(\w+)"([^>]*)>""").findAll(it.readText()) }
        .associate { it.groupValues[1] to it.groupValues[2] }

    private val used: Set<String> = File("src/main").walk()
        .filter { it.extension == "kt" || (it.extension == "xml" && !it.parentFile.name.startsWith("values-")) }
        .flatMap { Regex("""(?:R\.string\.|@string/)(\w+)""").findAll(it.readText()) }
        .map { it.groupValues[1] }.toSet()

    private fun missing(folder: String): List<String> = (strings("values").filterValues { "translatable" !in it }.keys -
        strings(folder).keys).filter { it in used && it !in SAME_EVERYWHERE }.sorted()

    @Test
    fun indonesianIsComplete() = assertEquals(emptyList<String>(), missing("values-in"))

    @Test
    fun arabicIsComplete() = assertEquals(emptyList<String>(), missing("values-ar"))

    private companion object {
        /** Digits, symbols, names of fonts and websites. */
        val SAME_EVERYWHERE = setOf(
            "_9", "_10", "timer_done_icon", "dhikr_counter", "font_poppins", "font_outfit",
        )
    }
}
