package app.sakinalauncher

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.core.view.drawToBitmap
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.sakinalauncher.data.AppModel
import app.sakinalauncher.ui.AppDrawerAdapter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Visual renders: inflates the REAL layouts with the REAL theme tokens and writes
 * PNGs to app/build/renders/, so the UI can be reviewed without a device or
 * emulator (Robolectric NATIVE graphics draws with Skia). Text that the app sets
 * at runtime is filled in here the way the fragments do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-hdpi")
class UiRenderTest {

    private val outDir = File("build/renders").apply { mkdirs() }

    private fun activity(): Activity =
        Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun save(name: String, root: View, widthPx: Int, heightPx: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, widthPx, heightPx)
        val bmp = root.drawToBitmap(Bitmap.Config.ARGB_8888)
        val out = File(outDir, "$name.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("RENDER ${out.absolutePath}")
    }

    private fun findText(root: View, id: Int): TextView = root.findViewById(id)

    @Test
    fun renderHome() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.fragment_home, null) as ViewGroup
        // Wallpaper stand-in: mid-tone photo-like grey-blue (light theme, black ink).
        root.setBackgroundColor(Color.rgb(196, 189, 176))
        root.findViewById<View>(R.id.homeWash).visibility = View.VISIBLE
        root.findViewById<View>(R.id.homeClockWash).visibility = View.VISIBLE
        root.findViewById<View>(R.id.dateTimeLayout).visibility = View.VISIBLE
        findText(root, R.id.date).text = "Mon, 06 Oct"
        val labels = listOf(
            R.id.homeApp1 to "Phone", R.id.homeApp2 to "Messages",
            R.id.homeApp3 to "Camera", R.id.homeApp4 to "Instagram",
            R.id.homeApp5 to "WhatsApp", R.id.homeApp6 to "Maps",
            R.id.homeApp7 to "Gmail", R.id.homeApp8 to "YouTube",
            R.id.homeApp9 to "Notes", R.id.homeApp10 to "Files",
        )
        labels.forEach { (id, label) ->
            val tv = findText(root, id)
            tv.visibility = View.VISIBLE
            tv.text = label
        }
        root.findViewById<View>(R.id.tvScreenTime).visibility = View.VISIBLE
        findText(root, R.id.tvScreenTime).text = "2h 11m"
        root.findViewById<View>(R.id.tvScreenTimeGoal).visibility = View.VISIBLE
        findText(root, R.id.tvScreenTimeGoal).text = "1h 20m of 2h"
        root.findViewById<View>(R.id.firstRunTips).visibility = View.VISIBLE
        save("home", root, 540, 1200)
    }

    @Test
    fun renderDrawerRowsMindful() {
        val a = activity()
        val container = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_glass_scrim)
            setPadding(0, 32, 0, 32)
        }
        fun addRow(label: String, sublabel: String = "", mindful: Boolean, picker: Boolean) {
            val row = LayoutInflater.from(a).inflate(R.layout.adapter_app_drawer, container, false) as View
            findText(row, R.id.appTitle).text = label
            val sub = row.findViewById<TextView>(R.id.appTitleSub)
            sub.visibility = if (sublabel.isEmpty()) View.GONE else View.VISIBLE
            sub.text = sublabel
            val check = row.findViewById<View>(R.id.mindfulCheck)
            val checkBg = row.findViewById<View>(R.id.mindfulCheckBg)
            val glyph = row.findViewById<View>(R.id.mindfulCheckGlyph)
            check.visibility = if (mindful || picker) View.VISIBLE else View.GONE
            checkBg.visibility = if (picker) View.VISIBLE else View.GONE
            checkBg.isSelected = mindful
            glyph.visibility = if (mindful) View.VISIBLE else View.GONE
            row.findViewById<View>(R.id.otherProfileIndicator).visibility = View.GONE
            // Add with the row's own layout params (fixed 52dp from XML) — passing
            // explicit WRAP_CONTENT here would override the fixed height and make
            // sublabel rows taller than plain rows again.
            container.addView(row)
        }
        // Normal drawer: quiet check glyph only on opted-in apps.
        addRow("Instagram", mindful = true, picker = false)
        addRow("WhatsApp", mindful = false, picker = false)
        addRow("Settings", sublabel = "com.android.settings", mindful = true, picker = false)
        // Mindful picker: every row shows the checkbox (ring = off, filled = on).
        addRow("Instagram", mindful = true, picker = true)
        addRow("WhatsApp", mindful = false, picker = true)
        save("drawer_rows_mindful", container, 540, 1200)
    }

    @Test
    fun renderMuslimCenter() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.fragment_muslim_center, null) as ViewGroup
        findText(root, R.id.nextPrayerName).text = "Maghrib"
        findText(root, R.id.nextPrayer).text = "18:08"
        findText(root, R.id.subuhName).text = "Fajr"
        findText(root, R.id.dzuhurName).text = "Dhuhr"
        findText(root, R.id.asharName).text = "Asr"
        findText(root, R.id.maghribName).text = "Maghrib"
        findText(root, R.id.isyaName).text = "Isha"
        findText(root, R.id.subuhTime).text = "04:39"
        findText(root, R.id.dzuhurTime).text = "11:56"
        findText(root, R.id.asharTime).text = "15:17"
        findText(root, R.id.maghribTime).text = "17:49"
        findText(root, R.id.isyaTime).text = "19:02"
        findText(root, R.id.location).text = "Jakarta, Indonesia"
        findText(root, R.id.morningDhikrCount).text = "24"
        findText(root, R.id.eveningDhikrCount).text = "24"
        findText(root, R.id.afterPrayerDhikrCount).text = "13"
        save("muslim_center", root, 540, 1200)
    }

    @Test
    fun renderMindfulDialog() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.dialog_mindful_launch, null)
        // The real dialog sits on a dim shade over the home screen; stand-in here.
        root.setBackgroundColor(Color.rgb(120, 116, 110))
        findText(root, R.id.mindfulCountdown).text = "3"
        findText(root, R.id.mindfulTitle).text = "Instagram"
        save("mindful_dialog", root, 540, 900)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-hdpi")
    fun renderAppGroupPickerDark() = renderAppGroupPicker("app_group_picker_dark")

    @Test
    fun renderAppGroupPickerLight() = renderAppGroupPicker("app_group_picker")

    private fun renderAppGroupPicker(name: String) {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.dialog_group_apps, null)
        root.setBackgroundColor(Color.rgb(120, 116, 110))
        findText(root, R.id.dialogTitle).text = "Social"
        findText(root, R.id.dialogNegative).setText(R.string.close)
        findText(root, R.id.dialogPositive).setText(R.string.save)
        val apps = listOf("Instagram" to true, "WhatsApp" to true, "Calendar" to false,
            "A very long application name that cannot fit on one row" to false, "Maps" to false)
        root.findViewById<ListView>(R.id.appChoices).adapter =
            object : ArrayAdapter<Pair<String, Boolean>>(a, 0, apps) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val row = LayoutInflater.from(a).inflate(R.layout.item_group_app_choice, parent, false)
                    val (label, checked) = apps[position]
                    findText(row, R.id.appChoiceLabel).text = label
                    row.findViewById<View>(R.id.appChoiceCheckBg).isSelected = checked
                    row.findViewById<View>(R.id.appChoiceCheckGlyph).visibility =
                        if (checked) View.VISIBLE else View.INVISIBLE
                    return row
                }
            }
        save(name, root, 540, 1200)
    }

    @Test
    fun renderDrawerWithGroupAtLargeText() {
        RuntimeEnvironment.setFontScale(1.5f)
        renderDrawerWithGroup("drawer_with_group_large_text")
    }

    @Test
    fun renderDrawerWithGroupAtNormalText() = renderDrawerWithGroup("drawer_with_group")

    private fun renderDrawerWithGroup(name: String) {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.fragment_app_drawer, null)
        root.setBackgroundColor(Color.rgb(196, 189, 176))
        root.findViewById<View>(R.id.newGroup).visibility = View.VISIBLE
        val list = root.findViewById<RecyclerView>(R.id.recyclerView)
        list.layoutManager = LinearLayoutManager(a)
        list.adapter = AppDrawerAdapter(1, Gravity.START, {}, {}, {}, {}, { _, _ -> }).apply {
            setAppList(
                listOf(AppModel.Group("1", "Social", 4)) + listOf("Calendar", "Camera", "Chrome").map {
                    AppModel.App(it, null, "com.$it", null, false, android.os.Process.myUserHandle())
                }
            )
        }
        save(name, root, 540, 1200)
    }

    @Test
    fun renderSettings() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.fragment_settings, null)
        // Settings scrolls over the wallpaper; stand-in mid-tone like home.
        root.setBackgroundColor(Color.rgb(196, 189, 176))
        root.findViewById<View>(R.id.settingsDim).visibility = View.GONE
        save("settings", root, 540, 1200)
    }

    @Test
    fun renderNoteComposer() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.fragment_note_panel, null)
        root.setBackgroundColor(Color.rgb(196, 189, 176))
        val input = root.findViewById<androidx.appcompat.widget.AppCompatEditText>(R.id.input)
        input.setText("Tambah catatan...")
        // Reveal the composer row (LinearLayout containing input + send).
        val composer = input.parent as ViewGroup
        composer.visibility = View.VISIBLE
        save("note_composer", composer, 540, 200)
    }

    @Test
    fun renderTimerDoneDialog() {
        val a = activity()
        val root = LayoutInflater.from(a).inflate(R.layout.dialog_timer_done, null)
        root.setBackgroundColor(Color.rgb(120, 116, 110))
        findText(root, R.id.dialogTitle).text = "Time's up"
        findText(root, R.id.dialogMessage).text = "Your timer has finished."
        findText(root, R.id.dialogPositive).text = "Add time"
        findText(root, R.id.dialogNegative).text = "Close"
        save("timer_done_dialog", root, 540, 1200)
    }
}
