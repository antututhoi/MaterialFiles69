package me.zhanghai.android.files.mix69

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.R
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.mod69.Mod69SettingsBackup
import me.zhanghai.android.files.settings.SettingsActivity

/** Settings: one page, every line opens its window. */
class MixSettingsActivity : MixActivity() {
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) MixStat.load({ Mod69SettingsBackup.export(this, uri) }) { say(if (it == null) "It could not be saved" else "Settings saved") }
    }
    private val import = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) MixStat.load({ Mod69SettingsBackup.import(this, uri) }) {
            if (it == null) say("This file can't be used") else {
                MixSkin.reload()
                MixStore.reload()
                MixButtons.reload()
                recreate()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fill()
        when (intent.getStringExtra(OPEN)) {
            "auto" -> MixAuto.window(this)
            "more" -> more()
        }
    }

    private fun fill() {
        title("Settings")
        content.removeAllViews()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun line(name: String, text: String, f: () -> Unit) {
            list.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(21), dp(10), dp(12), dp(10))
                background = pressBg()
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(mixText(name, 13.5f, mc(C.TEXT), true))
                    addView(mixText(text, 12.5f, mc(C.DIM), false, 4), lp(WRAP, WRAP).apply { topMargin = dp(1) })
                }, lp(0, WRAP, 1f))
                addView(iconView(R.drawable.mix_ic_expand_more, mc(C.ACCENT), 22f, 34f))
                setOnClickListener { f() }
            }, lp(MATCH, WRAP))
            if (MixSkin.current.isLight) list.addView(View(this).apply { setBackgroundColor(mc(C.LINE)) }, lp(MATCH, 1))
        }
        line("SKINS", MixSkin.current.name) { MixColors.skins(this) { changed() } }
        line("BUTTONS", "Which entries the bars and menus have, and their order") { MixButtons.showEditor(this) { } }
        line("MORE SETTINGS", "Bars, tabs, deleting, tasks, date format, export") { more() }
        line("AUTO TASKS", MixAuto.summary()) { MixAuto.window(this) { fill() } }
        line("COMPONENTS", "Viewers inside this app") { components() }
        line("LANGUAGES", Locale.getDefault().displayLanguage) { language() }
        line("MATERIAL FILES SETTINGS", "Root, passwords, standard folders, network, FTP, the normal look") { startActivity(Intent(this, SettingsActivity::class.java)) }
        line("ABOUT", "69-Material Files ${BuildConfig.VERSION_NAME}\nMade from Material Files by Hai Zhang (free software, GPL 3)") { about() }
        content.addView(ScrollView(this).apply { addView(list) })
    }

    private fun changed() {
        MixSkin.reload()
        frame()
        fill()
    }

    private fun more() {
        MixDialog(this, "More Settings", wide = true).apply {
            fun c(t: String, text: String?, on: Boolean, f: (Boolean) -> Unit) = check(t, on, text, left = true, onChange = f)
            c("Select by icon", "A tap on the picture of a file marks it", MixPrefs.selectByIcon) { MixPrefs.selectByIcon = it }
            c("Animations", "Off = everything changes at once", MixPrefs.animations) { MixPrefs.animations = it }
            c("Undo", "Main menu > Undo takes back the last move, rename or delete", MixPrefs.undo) { MixPrefs.undo = it }
            c("Recycle/Trash Bin", "The delete window can send files to the bin. Holding the Delete button does it at once", Mod69Bin.enabled(this@MixSettingsActivity)) {
                MixPrefs.sp.edit().putBoolean(Mod69Bin.PREF_ENABLED, it).apply()
            }
            c("Remember delete option", "The bin tick in the delete window stays as you left it", MixPrefs.rememberDelete) { MixPrefs.rememberDelete = it }
            c("Back button", "Back goes to the folder you were in before. Off = one folder up", MixPrefs.backHistory) { MixPrefs.backHistory = it }
            c("Open archive", "A tap on a zip shows what is inside", MixPrefs.openArchive) { MixPrefs.openArchive = it }
            c("Show Toast", "The short coloured messages", MixPrefs.showToast) { MixPrefs.showToast = it }
            c("Full wake lock", "The screen stays on while the task window is open", MixPrefs.wakeLock) { MixPrefs.wakeLock = it }
            c("Show tab close button", null, MixPrefs.tabClose) { MixPrefs.tabClose = it }
            c("Swipe between tabs", null, MixPrefs.swipeTabs) { MixPrefs.swipeTabs = it }
            c("Swiping in first and last tabs", "First tab: opens the side panel. Last tab: makes a new tab", MixPrefs.swipeEnds) { MixPrefs.swipeEnds = it }
            c("Tab Loop", "After the last tab comes the first one", MixPrefs.tabLoop) { MixPrefs.tabLoop = it }
            c("Merge tasks", "Copying from several folders makes one task", MixPrefs.mergeTasks) { MixPrefs.mergeTasks = it }
            c("Tap to execute", "A tap on the task button starts the last task here, holding it shows the list", MixPrefs.tapToExecute) { MixPrefs.tapToExecute = it }
            c("Startup Lock", "The app asks for the phone's screen lock when it starts", MixPrefs.sp.getBoolean("mod69_startup_lock", false)) {
                MixPrefs.sp.edit().putBoolean("mod69_startup_lock", it).apply()
            }
            c("Split action bar", "Action buttons get their own row", MixPrefs.splitBar) { MixPrefs.splitBar = it }
            c("Bottom bar", "The title is at the bottom of the screen", MixPrefs.bottomBar) { MixPrefs.bottomBar = it }
            c("Tab bar", null, MixPrefs.tabBar) { MixPrefs.tabBar = it }
            c("Tool bar", null, MixPrefs.toolBar) { MixPrefs.toolBar = it }
            c("Breadcrumb", "The path line under the tabs", MixPrefs.breadcrumb) { MixPrefs.breadcrumb = it }
            c("MiXplorer-style screen", "Off = the normal look of Material Files", MixPrefs.on) {
                MixPrefs.on = it
                say(if (it) "On" else "The normal look comes when you go back to the files")
            }
            row("Text size: ${MixPrefs.textScale} %") { dismiss(); scale("Text size", MixPrefs.textScale) { MixPrefs.textScale = it } }
            row("Row size: ${MixPrefs.rowScale} %") { dismiss(); scale("Row size", MixPrefs.rowScale) { MixPrefs.rowScale = it } }
            row("Custom datetime format") { dates() }
            row("Reset") {
                ask("Reset", "All switches, buttons, skins and view modes of this screen go back to how they were at the start. Bookmarks and storages stay.", "Reset") {
                    val e = MixPrefs.sp.edit()
                    MixPrefs.sp.all.keys.filter { it.startsWith("mix69_") }.forEach { e.remove(it) }
                    e.apply()
                    MixSkin.reload()
                    MixStore.reload()
                    MixButtons.reload()
                    dismiss()
                    changed()
                }
            }
            row("Export", "All settings to one file") { export.launch("69-material-files-settings.json") }
            row("Import") { import.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }
            dialog.setOnDismissListener { if (!isFinishing) changed() }
            show()
        }
    }

    private fun scale(title: String, now: Int, set: (Int) -> Unit) = MixDialog(this, title).apply {
        add(MixRadioGroup(this@MixSettingsActivity, listOf(80, 90, 100, 110, 120, 135, 150).map { "$it %" }, listOf(80, 90, 100, 110, 120, 135, 150).indexOf(now)) {
            set(listOf(80, 90, 100, 110, 120, 135, 150)[it])
            dismiss()
            changed()
            more()
        })
        show()
    }

    private fun dates() {
        MixDialog(this, "Custom datetime format").apply {
            val sample = text("", mc(C.DIM), 13f, true)
            val f = MixField(context, "Pattern (empty = automatic)", MixPrefs.datePattern)
            fun show() {
                val p = f.value.trim()
                sample.text = if (p.isEmpty()) MixFormat.date(System.currentTimeMillis() - 5_000_000) else runCatching { SimpleDateFormat(p, Locale.getDefault()).format(Date()) }.getOrDefault("This pattern has a mistake")
            }
            add(f, top = 6f)
            text("Examples:  M/d/yyyy HH:mm:ss    yyyy-MM-dd HH:mm    dd MMM yyyy", mc(C.DIM), 11f)
            f.edit.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun onTextChanged(t: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun afterTextChanged(t: android.text.Editable?) = show()
            })
            show()
            button("Cancel")
            button("Save", keep = true) {
                val p = f.value.trim()
                if (p.isNotEmpty() && runCatching { SimpleDateFormat(p, Locale.getDefault()) }.isFailure) say("This pattern has a mistake") else {
                    MixPrefs.datePattern = p
                    dismiss()
                }
            }
            this.show()
        }
    }

    private fun components() = MixDialog(this, "Components").apply {
        text("What this app may open by itself. The rest goes to your other apps.", mc(C.DIM), 11.5f, top = 0f)
        for ((id, name) in MixViewer.parts) check(name, MixPrefs.sp.getBoolean("mix69_part_$id", true)) { MixPrefs.sp.edit().putBoolean("mix69_part_$id", it).apply() }
        button("OK")
        show()
    }

    private fun language() {
        if (Build.VERSION.SDK_INT >= 33) MixWindows.launch(this, Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", packageName, null)))
        else MixWindows.launch(this, Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS))
    }

    private fun about() = startActivity(Intent(this, me.zhanghai.android.files.about.AboutActivity::class.java))

    companion object {
        const val OPEN = "open"
    }
}
