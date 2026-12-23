package app.sakinalauncher

import android.app.Dialog
import android.content.ComponentName
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.view.children
import androidx.core.view.isVisible
import app.sakinalauncher.data.AppGroupMember
import app.sakinalauncher.data.AppGroupStore
import app.sakinalauncher.data.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/** Creating, placing and opening app groups in the running launcher. */
class AppGroupFlowTest : LauncherFlowTest() {

    private val store = AppGroupStore(prefs)


    private fun member(packageName: String) =
        AppGroupMember(packageName, "$packageName.Main", me.toString())

    private fun Dialog.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun Dialog.tap(id: Int) { findViewById<View>(id).performClick(); settle() }
    private fun Dialog.options() = findViewById<LinearLayout>(R.id.dialogOptions).children
        .map { it as TextView }.toList()

    private fun Dialog.tapOption(label: String) {
        options().first { it.text.toString() == label }.performClick()
        settle()
    }

    private fun Dialog.tick(label: String) {
        val list = findViewById<ListView>(R.id.appChoices)
        val position = (0 until list.adapter.count).first {
            list.adapter.getView(it, null, list)
                .findViewById<TextView>(R.id.appChoiceLabel).text.toString() == label
        }
        shadowOf(list).performItemClick(position)
        settle()
    }

    private fun Dialog.nameField() =
        findViewById<ViewGroup>(R.id.dialogInputContainer).getChildAt(0) as EditText

    private fun drawerTitles() =
        drawerRows().map { it.findViewById<TextView>(R.id.appTitle).text.toString() }.filter { it.isNotEmpty() }

    @Test
    fun aGroupCreatedWhilePickingAHomeAppGoesIntoThatSlot() {
        openDrawer(Constants.FLAG_SET_HOME_APP_1)
        val newGroup = activity.findViewById<View>(R.id.newGroup)
        assertTrue(newGroup.isVisible)

        newGroup.performClick()
        settle()
        dialog().nameField().setText("Social")
        dialog().tap(R.id.dialogPositive)
        assertEquals("Social", dialog().text(R.id.dialogTitle))
        dialog().tick("Chat")
        dialog().tick("Mail")
        assertEquals("2 apps", dialog().text(R.id.chosenCount))
        dialog().tap(R.id.dialogPositive)

        assertEquals(R.id.mainFragment, navController().currentDestination?.id)
        assertEquals("Social", homeSlot1().text.toString())
        assertEquals(
            setOf("com.chat", "com.mail"),
            store.getGroups().single().members.map { it.packageName }.toSet(),
        )
    }

    @Test
    fun aGroupNeedsANameAndAtLeastOneApp() {
        openDrawer(Constants.FLAG_SET_HOME_APP_1)
        activity.findViewById<View>(R.id.newGroup).performClick()
        settle()

        dialog().tap(R.id.dialogPositive)
        assertEquals("Give the group a name", ShadowToast.getTextOfLatestToast())

        dialog().nameField().setText("Social")
        dialog().tap(R.id.dialogPositive)
        dialog().tap(R.id.dialogPositive)
        assertEquals("Choose at least one app", ShadowToast.getTextOfLatestToast())
        assertTrue(store.getGroups().isEmpty())
    }

    @Test
    fun tappingAGroupOnHomeListsItsInstalledAppsAndOpensTheChosenOne() {
        val group = store.create("Social", listOf(member("com.mail"), member("com.gone"), member("com.chat")))
        prefs.setHomeSlot(1, group.name, group.slotReference)
        controller.pause().resume()
        settle()
        assertEquals("Social", homeSlot1().text.toString())

        tap(homeSlot1())
        settle()

        assertEquals(listOf("Chat", "Mail"), dialog().options().map { it.text.toString() })
        dialog().tapOption("Mail")
        assertEquals(ComponentName("com.mail", "com.mail.Main"), lastLaunched())
    }

    @Test
    fun pressingHomeClosesAnOpenGroup() {
        val group = store.create("Social", listOf(member("com.mail")))
        prefs.setHomeSlot(1, group.name, group.slotReference)
        controller.pause().resume()
        settle()
        tap(homeSlot1())
        settle()
        val open = dialog()
        assertTrue(open.isShowing)

        controller.pause()

        assertFalse(open.isShowing)
    }

    @Test
    fun groupsLeadTheDrawerAndCanBePickedForASlotButNotForASwipe() {
        store.create("Zzz last by name", listOf(member("com.mail"), member("com.gone")))

        openDrawer(Constants.FLAG_LAUNCH_APP)
        assertEquals(listOf("Zzz last by name", "Chat", "Mail", "Maps"), drawerTitles())
        assertEquals("1 app", drawerRows()[0].findViewById<TextView>(R.id.appTitleSub).text.toString())
        assertFalse(activity.findViewById<View>(R.id.newGroup).isVisible)
        navController().popBackStack()
        settle()

        openDrawer(Constants.FLAG_SET_SWIPE_LEFT_APP)
        assertEquals(listOf("Chat", "Mail", "Maps"), drawerTitles())
        navController().popBackStack()
        settle()

        openDrawer(Constants.FLAG_SET_HOME_APP_1)
        drawerRows()[0].findViewById<View>(R.id.appTitle).performClick()
        settle()
        assertEquals("Zzz last by name", homeSlot1().text.toString())
    }

    private fun search(text: String) {
        activity.findViewById<SearchView>(R.id.search).setQuery(text, false)
        settle()
    }

    @Test
    fun deletingAGroupWhileSearchingDoesNotOpenTheRemainingMatch() {
        store.create("Chatting", listOf(member("com.mail")))
        openDrawer(Constants.FLAG_LAUNCH_APP)
        search("chat")
        assertEquals(listOf("Chatting", "Chat"), drawerTitles())

        drawerRows()[0].findViewById<View>(R.id.appTitle).performLongClick()
        settle()
        dialog().tapOption("Delete group")
        dialog().tap(R.id.dialogPositive)

        assertEquals(null, lastLaunched())
        assertEquals(listOf("Chat", "Mail", "Maps"), drawerTitles())
    }

    @Test
    fun searchOpensASingleMatchingAppButNotAGroup() {
        store.create("Social", listOf(member("com.chat")))
        openDrawer(Constants.FLAG_LAUNCH_APP)

        search("soc")
        assertEquals(null, ShadowDialog.getLatestDialog())
        search("map")

        assertEquals(ComponentName("com.maps", "com.maps.Main"), lastLaunched())
    }

    @Test
    fun aGroupNamedLikeAnAppDoesNotAddAPackageNameToThatApp() {
        store.create("Maps", listOf(member("com.chat")))
        openDrawer(Constants.FLAG_LAUNCH_APP)

        val mapsApp = drawerRows()[3]
        assertEquals("Maps", mapsApp.findViewById<TextView>(R.id.appTitle).text.toString())
        assertFalse(mapsApp.findViewById<View>(R.id.appTitleSub).isVisible)
    }

    @Test
    fun reopeningTheDrawerBeforeTheOldOneIsGoneDoesNotCrash() {
        openDrawer(Constants.FLAG_LAUNCH_APP)
        navController().popBackStack()

        openDrawer(Constants.FLAG_LAUNCH_APP)

        assertEquals(listOf("Chat", "Mail", "Maps"), drawerTitles())
    }

    @Test
    fun openingAnAppFromAGroupInTheDrawerReturnsHome() {
        store.create("Social", listOf(member("com.chat")))
        openDrawer(Constants.FLAG_LAUNCH_APP)

        drawerRows()[0].findViewById<View>(R.id.appTitle).performClick()
        settle()
        dialog().tapOption("Chat")

        assertEquals(ComponentName("com.chat", "com.chat.Main"), lastLaunched())
        assertEquals(R.id.mainFragment, navController().currentDestination?.id)
    }

    @Test
    fun editingAGroupKeepsAppsThatAreNotInstalledRightNow() {
        val group = store.create("Social", listOf(member("com.chat"), member("com.gone")))
        openDrawer(Constants.FLAG_LAUNCH_APP)

        drawerRows()[0].findViewById<View>(R.id.appTitle).performLongClick()
        settle()
        dialog().tapOption("Edit apps")
        dialog().tick("Maps")
        dialog().tick("Chat")
        dialog().tap(R.id.dialogPositive)

        assertEquals(
            setOf("com.maps", "com.gone"),
            store.getGroup(group.id)?.members?.map { it.packageName }?.toSet(),
        )
    }

    @Test
    fun deletingFromSettingsAsksFirstAndUpdatesTheCount() {
        val group = store.create("Social", listOf(member("com.chat")))
        navController().navigate(R.id.settingsFragment)
        settle()
        val value = activity.findViewById<TextView>(R.id.appGroupsValue)
        assertEquals("1", value.text.toString())

        value.performClick()
        dialog().tapOption("Social")
        dialog().tapOption("Delete group")
        assertEquals(listOf(group), store.getGroups())
        dialog().tap(R.id.dialogPositive)

        assertTrue(store.getGroups().isEmpty())
        assertEquals("0", value.text.toString())
    }
}
