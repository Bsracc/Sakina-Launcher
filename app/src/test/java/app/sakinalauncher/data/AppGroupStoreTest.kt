package app.sakinalauncher.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** App groups and the Home slots that point at them, through real SharedPreferences. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppGroupStoreTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(context)
    private val store get() = AppGroupStore(prefs)

    private val chat = AppGroupMember("com.chat", "com.chat.Main", "UserHandle{0}")
    private val workChat = AppGroupMember("com.chat", "com.chat.Main", "UserHandle{10}")
    private val mail = AppGroupMember("com.mail", null, "UserHandle{0}")

    private fun putInSlot(location: Int, group: AppGroup) =
        prefs.setHomeSlot(location, group.name, group.slotReference)

    @Test
    fun aCreatedGroupIsReadBackWithItsNameAndApps() {
        store.create("  Social \"&\" عائلة ", listOf(chat, workChat, mail, chat))

        val group = store.getGroups().single()
        assertEquals("Social \"&\" عائلة", group.name)
        assertEquals(listOf(chat, workChat, mail), group.members)
    }

    @Test
    fun editingOneGroupLeavesTheOthersAlone() {
        val social = store.create("Social", listOf(chat))
        val work = store.create("Work", listOf(mail))

        store.setMembers(social.id, listOf(mail))

        assertEquals(listOf(mail), store.getGroup(social.id)?.members)
        assertEquals(work, store.getGroup(work.id))
    }

    @Test
    fun renamingAGroupUpdatesItsHomeSlotButKeepsACustomSlotName() {
        val group = store.create("Social", listOf(chat))
        putInSlot(2, group)
        putInSlot(10, group)
        prefs.setAppName(10, "Friends")

        store.rename(group.id, "People")

        assertEquals("People", store.getGroup(group.id)?.name)
        assertEquals("People", prefs.appName2)
        assertEquals("Friends", prefs.appName10)
    }

    @Test
    fun deletingAGroupEmptiesOnlyTheSlotsThatShowedIt() {
        val group = store.create("Social", listOf(chat))
        putInSlot(1, group)
        prefs.appName3 = "Mail"
        prefs.appPackage3 = "com.mail"

        store.delete(group.id)

        assertTrue(store.getGroups().isEmpty())
        assertEquals("", prefs.appName1)
        assertEquals("", prefs.appPackage1)
        assertEquals("com.mail", prefs.appPackage3)
    }

    @Test
    fun aGroupReplacesEverythingTheSlotHeldBefore() {
        prefs.appName4 = "Pinned"
        prefs.appPackage4 = "com.pinned"
        prefs.appActivityClassName4 = "com.pinned.Main"
        prefs.appUser4 = "UserHandle{10}"
        prefs.isShortcut4 = true
        prefs.shortcutId4 = "shortcut"
        val group = store.create("Social", listOf(chat))

        putInSlot(4, group)

        assertEquals("Social", prefs.getAppName(4))
        assertEquals(group.id, AppGroup.idFromSlot(prefs.getAppPackage(4)))
        assertEquals("", prefs.getAppActivityClassName(4))
        assertEquals("", prefs.getAppUser(4))
        assertEquals(false, prefs.getIsShortcut(4))
        assertEquals("", prefs.getShortcutId(4))
    }

    @Test
    fun aPackageNameIsNeverMistakenForAGroup() {
        assertNull(AppGroup.idFromSlot("com.chat"))
        assertNull(AppGroup.idFromSlot("group.app"))
        assertNull(AppGroup.idFromSlot(""))
        assertNull(AppGroup.idFromSlot("group:"))
    }

    @Test
    fun groupsAndTheirHomeSlotsSurviveABackup() {
        val group = store.create("Social", listOf(chat, workChat))
        putInSlot(1, group)
        val backup = ConfigBackup(context).exportJson()
        store.delete(group.id)

        assertTrue(ConfigBackup(context).importJson(backup))

        assertEquals(listOf(group), store.getGroups())
        assertEquals(group.id, AppGroup.idFromSlot(prefs.appPackage1))
    }

    @Test
    fun unreadableEntriesAreSkippedWithoutLosingTheRest() {
        assertEquals(emptyList<AppGroup>(), AppGroupCodec.decode("not-json"))
        val groups = AppGroupCodec.decode(
            """[{"id":"1","name":"Social","members":[{"package":""},{"package":"com.mail","user":"UserHandle{0}"}]},
               {"name":"No id"},{"id":"2","name":""},7]"""
        )
        assertEquals(listOf(AppGroup("1", "Social", listOf(mail))), groups)
    }
}
