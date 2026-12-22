package app.sakinalauncher

import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import app.sakinalauncher.data.AppGroupMember
import app.sakinalauncher.data.AppGroupStore
import app.sakinalauncher.data.Constants
import app.sakinalauncher.ui.AppDrawerAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDrawerRowsTest : LauncherFlowTest() {

    /** A wrong name here also means the wrong app opens. */
    @Test
    fun rowsDrawnWhileTheListIsChangingEndUpWithTheirOwnApp() {
        openDrawer(Constants.FLAG_LAUNCH_APP)
        val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
        val adapter = list.adapter as AppDrawerAdapter
        val withoutChat = adapter.currentList.filter { it.appLabel in setOf("Mail", "Maps") }

        adapter.setAppList(withoutChat)
        list.adapter = adapter // draws every row again before the new list has arrived
        drawerRows()
        settle()

        val titles = drawerRows().map { it.findViewById<TextView>(R.id.appTitle).text.toString() }
        assertEquals(listOf("Mail", "Maps"), titles.filter { it.isNotBlank() })
    }

    @Test
    fun pausingAnAppBelowAGroupMarksThatApp() {
        AppGroupStore(prefs).create("Social", listOf(AppGroupMember("com.chat", "com.chat.Main", me.toString())))
        openDrawer(Constants.FLAG_LAUNCH_APP)
        fun row(title: String) = drawerRows()
            .first { it.findViewById<TextView>(R.id.appTitle).text.toString() == title }

        row("Mail").findViewById<View>(R.id.appTitle).performLongClick()
        row("Mail").findViewById<View>(R.id.appMindful).performClick()
        settle()

        assertTrue(row("Mail").findViewById<View>(R.id.mindfulCheck).isVisible)
        assertFalse(row("Chat").findViewById<View>(R.id.mindfulCheck).isVisible)
    }
}
