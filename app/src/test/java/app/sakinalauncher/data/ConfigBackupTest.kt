package app.sakinalauncher.data

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Export and import through real SharedPreferences. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigBackupTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val mainPrefs: SharedPreferences
        get() = context.getSharedPreferences("app.sakinalauncher", Context.MODE_PRIVATE)

    private val notePrefs: SharedPreferences
        get() = context.getSharedPreferences("app.sakinalauncher.note_panel", Context.MODE_PRIVATE)

    private fun saveNoteAndTodo() {
        notePrefs.edit()
            .putString(
                NotePanelStore.KEY_NOTES,
                NotePanelCodec.encodeNotes(listOf(NoteMessage(id = "n1", text = "my note", createdAtMillis = 1000L))),
            )
            .putString(
                NotePanelStore.KEY_TODOS,
                NotePanelCodec.encodeTodos(listOf(TodoItem(id = "t1", text = "my todo", createdAtMillis = 2000L))),
            )
            .commit()
    }

    private fun noteTexts() =
        NotePanelCodec.decodeNotes(notePrefs.getString(NotePanelStore.KEY_NOTES, null)).map { it.text }

    private fun todoTexts() =
        NotePanelCodec.decodeTodos(notePrefs.getString(NotePanelStore.KEY_TODOS, null)).map { it.text }

    @Test
    fun wholeNumberScalesAreStillReadableAfterExportAndImport() {
        Prefs(context).textSizeScale = 1.0f
        Prefs(context).productiveDialogWidthScale = 1.0f
        val backup = ConfigBackup(context).exportJson()
        mainPrefs.edit().clear().commit()

        assertTrue(ConfigBackup(context).importJson(backup))

        assertEquals(1.0f, Prefs(context).textSizeScale, 0f)
        assertEquals(1.0f, Prefs(context).productiveDialogWidthScale, 0f)
    }

    @Test
    fun alreadyExportedFileWithIntegerScalesImportsAsReadableFloats() {
        val oldFile =
            """{"format":1,"prefs":{"TEXT_SIZE_SCALE":1,"PRODUCTIVE_DIALOG_WIDTH_SCALE":1},"notes":"[]","todos":"[]"}"""

        assertTrue(ConfigBackup(context).importJson(oldFile))

        assertEquals(1.0f, Prefs(context).textSizeScale, 0f)
        assertEquals(1.0f, Prefs(context).productiveDialogWidthScale, 0f)
    }

    @Test
    fun importOverwritesSettingsInTheBackupAndKeepsSettingsMissingFromIt() {
        mainPrefs.edit()
            .putString("IN_BACKUP", "current")
            .putString("NOT_IN_BACKUP", "current")
            .commit()

        assertTrue(ConfigBackup(context).importJson("""{"format":1,"prefs":{"IN_BACKUP":"restored"}}"""))

        assertEquals("restored", mainPrefs.getString("IN_BACKUP", null))
        assertEquals("current", mainPrefs.getString("NOT_IN_BACKUP", null))
    }

    @Test
    fun importReplacesNotesAndTodosEvenWhenTheBackupHasNone() {
        saveNoteAndTodo()

        assertTrue(ConfigBackup(context).importJson("""{"format":1,"prefs":{}}"""))

        assertEquals(emptyList<String>(), noteTexts())
        assertEquals(emptyList<String>(), todoTexts())
    }

    @Test
    fun corruptFileChangesNothing() {
        mainPrefs.edit().putString("IN_BACKUP", "current").commit()
        saveNoteAndTodo()

        assertFalse(ConfigBackup(context).importJson("not-json"))
        assertFalse(ConfigBackup(context).importJson("""{"format":1,"prefs":{"IN_BACKUP":"rest"""))
        assertFalse(ConfigBackup(context).importJson("""{"format":1}"""))

        assertEquals(mapOf("IN_BACKUP" to "current"), mainPrefs.all)
        assertEquals(listOf("my note"), noteTexts())
        assertEquals(listOf("my todo"), todoTexts())
    }
}
