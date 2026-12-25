package me.zhanghai.android.files.mix69

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import me.zhanghai.android.files.app.application

/** 69 mod: every switch of the MiXplorer-style screen. Kept in the app's normal settings, so Export / Import covers them. */
object MixPrefs {
    val sp: SharedPreferences get() = PreferenceManager.getDefaultSharedPreferences(application)

    private class Bool(val key: String, val def: Boolean) : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) = sp.edit { putBoolean(key, value) }
    }

    private class Str(val key: String, val def: String) : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getString(key, def) ?: def
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) = sp.edit { putString(key, value) }
    }

    private class Num(val key: String, val def: Int) : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) = sp.edit { putInt(key, value) }
    }

    /** The whole MiXplorer-style screen on / off (off = the normal Material Files look). */
    const val KEY_ON = "mix69_on"
    var on by Bool(KEY_ON, true)

    /** These pages colour the space behind the phone's own buttons themselves. */
    fun paintsBars(a: android.app.Activity) = a is MixActivity ||
        (on && (a is me.zhanghai.android.files.filelist.FileListActivity || a is me.zhanghai.android.files.mod69.Mod69DualActivity))

    var skinJson by Str("mix69_skin", "")
    var customSkins by Str("mix69_skins", "[]")
    var textScale by Num("mix69_text_scale", 100)
    var rowScale by Num("mix69_row_scale", 100)

    // ---- More settings
    var selectByIcon by Bool("mix69_select_by_icon", true)
    var animations: Boolean
        get() = !sp.getBoolean("mod69_no_animations", false)
        set(v) = sp.edit { putBoolean("mod69_no_animations", !v) }
    var undo by Bool("mix69_undo", true)
    var rememberDelete by Bool("mix69_remember_delete", false)
    var deleteToBin by Bool("mix69_delete_to_bin", true)
    var backHistory by Bool("mix69_back_history", true)
    var openArchive by Bool("mix69_open_archive", true)
    var showToast by Bool("mix69_show_toast", true)
    var wakeLock by Bool("mix69_wake_lock", true)
    var tabClose by Bool("mix69_tab_close", true)
    var swipeEnds by Bool("mix69_swipe_ends", false)
    var tabLoop by Bool("mix69_tab_loop", true)
    var mergeTasks by Bool("mix69_merge_tasks", false)
    var tapToExecute by Bool("mix69_tap_execute", true)
    var splitBar by Bool("mix69_split_bar", true)
    var bottomBar by Bool("mix69_bottom_bar", true)
    var tabBar by Bool("mix69_tab_bar", true)
    var toolBar by Bool("mix69_tool_bar", true)
    var breadcrumb by Bool("mix69_breadcrumb", true)
    var swipeTabs by Bool("mix69_swipe_tabs", true)

    // ---- View options
    var hiddenRecursive by Bool("mix69_hidden_recursive", false)
    var pullRefresh by Bool("mix69_pull_refresh", true)
    var pullHidden by Bool("mix69_pull_hidden", false)
    var thumbsWhileScrolling by Bool("mix69_thumbs_scrolling", true)
    var viewGlobal by Bool("mix69_view_global", false)
    var cropThumbs: Boolean
        get() = sp.getBoolean("mod69_crop_thumbnails", true)
        set(v) = sp.edit { putBoolean("mod69_crop_thumbnails", v) }
    var showThumbs by Bool("mix69_show_thumbs", true)
    var showExtensions: Boolean
        get() = sp.getBoolean("mod69_show_extensions", true)
        set(v) = sp.edit { putBoolean("mod69_show_extensions", v) }
    var fullNames by Bool("mix69_full_names", true)
    var folderPreview by Bool("mix69_folder_preview", true)
    var mediaSymbols by Bool("mix69_media_symbols", true)
    var highlightVisited: Boolean
        get() = sp.getBoolean("mod69_highlight_visited", true)
        set(v) = sp.edit { putBoolean("mod69_highlight_visited", v) }
    var pinch: Boolean
        get() = sp.getBoolean("mod69_pinch_zoom", true)
        set(v) = sp.edit { putBoolean("mod69_pinch_zoom", v) }
    var resetGrid by Bool("mix69_reset_sizes", false)
    var dragDrop by Bool("mix69_drag_drop", true)
    var hideBars by Bool("mix69_hide_bars", false)
    var dualLandscape by Bool("mix69_dual_landscape", true)
    var dualFull by Bool("mix69_dual_full", false)

    /** Everything that changes how a row looks: when this is the same, nothing has to be drawn again. */
    fun rowKey() = listOf(
        showThumbs, cropThumbs, thumbQuality, showExtensions, fullNames, folderPreview, mediaSymbols, highlightVisited, moreDetails, nameScale, iconScale,
        rowScale, textScale, foldersFirst, filesFirst, dotFirst, alphanumeric, sections, datePattern, pullRefresh, pullHidden,
    ).joinToString("|")
    var moreDetails by Bool("mix69_more_details", true)
    var thumbQuality by Num("mix69_thumb_quality", 256)

    /** two fingers: size of the names (up / down) and of the symbols in the plain lists (sideways), in percent */
    var nameScale by Num("mix69_name_scale", 100)
    var iconScale by Num("mix69_icon_scale", 100)

    /** two fingers sideways in Grid, Gallery ...: columns more or less than usual */
    fun moreColumns(m: MixMode) = sp.getInt("mix69_cols_${m.name}", 0)
    fun setMoreColumns(m: MixMode, n: Int) = sp.edit { putInt("mix69_cols_${m.name}", n) }
    fun resetSizes(m: MixMode) = sp.edit { remove("mix69_cols_${m.name}"); remove("mix69_name_scale"); remove("mix69_icon_scale") }

    // ---- Sort options
    var foldersFirst by Bool("mix69_folders_first", true)
    var filesFirst: Boolean
        get() = sp.getBoolean("mod69_files_first", false)
        set(v) = sp.edit { putBoolean("mod69_files_first", v) }
    var dotFirst by Bool("mix69_dot_first", true)
    var sortRecursive by Bool("mix69_sort_recursive", true)
    var alphanumeric by Bool("mix69_alphanumeric", true)
    var sections by Bool("mix69_sections", false)

    // ---- Side panel options
    var drawerDetailed by Bool("mix69_drawer_detailed", true)
    var drawerReorder by Bool("mix69_drawer_reorder", true)
    var drawerHistory by Bool("mix69_drawer_history", true)
    /** own switch: the one of the normal look had turned this list upside down */
    var drawerBottom by Bool("mix69_drawer_from_bottom", false)
    var drawerFold by Bool("mix69_drawer_fold", false)
    var storageBars: Boolean
        get() = sp.getBoolean("mod69_storage_bars", true)
        set(v) = sp.edit { putBoolean("mod69_storage_bars", v) }

    // ---- Search
    /** 0 contains, 1 prefix, 2 suffix, 3 words, 4 regex */
    var filterMode by Num("mix69_filter_mode", 0)

    var datePattern: String
        get() = sp.getString("mod69_date_format", "")?.trim().orEmpty()
        set(v) = sp.edit { putString("mod69_date_format", v) }

    fun str(key: String, def: String = ""): String = sp.getString("mix69_$key", def) ?: def
    fun putStr(key: String, v: String?) = sp.edit { if (v == null) remove("mix69_$key") else putString("mix69_$key", v) }
}
