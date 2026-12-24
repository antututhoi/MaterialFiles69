package me.zhanghai.android.files.mix69

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.json.JSONArray
import org.json.JSONObject

/** The colours that make up a skin; the label is what the skin editor shows. */
enum class C(val label: String) {
    BG("List background"),
    TEXT("File names"),
    DIM("Details (date, size)"),
    ACCENT("Main colour"),
    FOLDER("Folder icons"),
    FILE("File icons"),
    TITLE_BAR("Title bar"),
    TITLE_TEXT("Title text"),
    TITLE_DIM("Title second line"),
    TITLE_ICON("Title bar icons"),
    TAB_BAR("Tab bar"),
    TAB_TEXT("Tab names"),
    TAB_LINE("Line under the open tab"),
    PATH_TEXT("Path: current folder"),
    PATH_DIM("Path: other folders"),
    TOOL_BAR("Tool bar"),
    TOOL_ICON("Tool bar icons"),
    TOOL_PRESSED("Tool bar button while pressed"),
    SELECT("Selected rows"),
    SELECT_TEXT("Text of selected rows"),
    POPUP("Menus and windows"),
    POPUP_TEXT("Text in menus and windows"),
    PRESSED("Menu row while pressed"),
    SECTION("Section headers"),
    SECTION_TEXT("Section header text"),
    BUTTON("Window buttons"),
    BUTTON_TEXT("Window button text"),
    TOAST("Short messages"),
    TOAST_TEXT("Short message text"),
    LINE("Lines and empty bars"),
}

class MixSkin(val name: String, private val colors: IntArray, val tiles: Boolean = false, val custom: Boolean = false) {
    operator fun get(c: C): Int = colors[c.ordinal]

    val isLight: Boolean get() = ColorUtils.calculateLuminance(get(C.BG)) > 0.45
    val titleIsLight: Boolean get() = ColorUtils.calculateLuminance(get(C.TITLE_BAR)) > 0.55
    val tabIsLight: Boolean get() = ColorUtils.calculateLuminance(get(C.TAB_BAR)) > 0.55

    fun with(c: C, color: Int): MixSkin = MixSkin(name, colors.copyOf().also { it[c.ordinal] = color }, tiles, true)

    fun renamed(newName: String): MixSkin = MixSkin(newName, colors.copyOf(), tiles, true)

    fun withTiles(on: Boolean): MixSkin = MixSkin(name, colors.copyOf(), on, true)

    fun toJson(): JSONObject = JSONObject().put("name", name).put("tiles", tiles).put("custom", custom).apply {
        C.entries.forEach { put(it.name, "#%08X".format(get(it))) }
    }

    companion object {
        fun mix(a: Int, b: Int, part: Float): Int = ColorUtils.blendARGB(b, a, part) or 0xFF000000.toInt()

        /** Black skins like the owner's green one, in any main colour. */
        fun amoled(name: String, accent: Int): MixSkin {
            val black = Color.BLACK
            val text = 0xFFAAAAAA.toInt()
            val dim = 0xFF606060.toInt()
            return build(name, false) {
                when (it) {
                    C.BG, C.TITLE_BAR, C.TAB_BAR, C.TOOL_BAR, C.POPUP -> black
                    C.TEXT, C.POPUP_TEXT, C.BUTTON_TEXT -> text
                    C.DIM, C.TITLE_DIM, C.SECTION_TEXT -> dim
                    C.PATH_DIM -> 0xFF4B4B4B.toInt()
                    C.PATH_TEXT, C.SELECT_TEXT, C.TOOL_PRESSED -> Color.WHITE
                    C.SELECT -> mix(accent, black, .4f)
                    C.BUTTON -> mix(accent, black, .22f)
                    C.PRESSED -> 0xFF303030.toInt()
                    C.SECTION -> 0xFF0F0F0F.toInt()
                    C.TOAST_TEXT -> black
                    C.LINE -> 0xFF222222.toInt()
                    else -> accent
                }
            }
        }

        fun dark(name: String, accent: Int): MixSkin = build(name, true) {
            when (it) {
                C.BG -> 0xFF121212.toInt()
                C.TITLE_BAR, C.TOOL_BAR -> 0xFF1F1F1F.toInt()
                C.TAB_BAR -> 0xFF1A1A1A.toInt()
                C.POPUP -> 0xFF232323.toInt()
                C.TEXT, C.POPUP_TEXT -> 0xFFE0E0E0.toInt()
                C.TITLE_TEXT, C.TITLE_ICON, C.TAB_TEXT, C.PATH_TEXT, C.TOOL_ICON, C.SELECT_TEXT -> 0xFFF5F5F5.toInt()
                C.DIM, C.TITLE_DIM, C.SECTION_TEXT -> 0xFF8A8A8A.toInt()
                C.PATH_DIM -> 0xFF7A7A7A.toInt()
                C.FOLDER -> 0xFF9E9E9E.toInt()
                C.TOOL_PRESSED, C.PRESSED -> 0xFF3A3A3A.toInt()
                C.SELECT -> mix(accent, 0xFF121212.toInt(), .38f)
                C.SECTION -> 0xFF1C1C1C.toInt()
                C.BUTTON -> mix(accent, 0xFF232323.toInt(), .30f)
                C.BUTTON_TEXT -> 0xFFEEEEEE.toInt()
                C.TOAST_TEXT -> Color.WHITE
                C.LINE -> 0xFF333333.toInt()
                else -> accent
            }
        }

        fun light(name: String, accent: Int): MixSkin = build(name, true) {
            when (it) {
                C.BG, C.POPUP -> 0xFFFAFAFA.toInt()
                C.TITLE_BAR -> accent
                C.TAB_BAR -> mix(accent, Color.WHITE, .85f)
                C.TOOL_BAR -> 0xFFE4E4E4.toInt()
                C.TITLE_TEXT, C.TITLE_ICON, C.TAB_TEXT, C.TOAST_TEXT -> Color.WHITE
                C.TITLE_DIM -> 0xDDFFFFFF.toInt()
                C.TAB_LINE -> 0xFFB3E5FC.toInt()
                C.TEXT, C.POPUP_TEXT, C.PATH_TEXT -> 0xFF222222.toInt()
                C.DIM, C.SECTION_TEXT -> 0xFF777777.toInt()
                C.PATH_DIM -> 0xFF888888.toInt()
                C.TOOL_ICON -> 0xFF444444.toInt()
                C.FOLDER -> 0xFF8D8D8D.toInt()
                C.TOOL_PRESSED, C.PRESSED -> 0xFFD0D0D0.toInt()
                C.SELECT -> mix(accent, Color.WHITE, .32f)
                C.SELECT_TEXT -> 0xFF111111.toInt()
                C.SECTION -> 0xFFE6E6E6.toInt()
                C.BUTTON -> mix(accent, Color.WHITE, .20f)
                C.BUTTON_TEXT -> 0xFF222222.toInt()
                C.LINE -> 0xFFDDDDDD.toInt()
                else -> accent
            }
        }

        private fun build(name: String, tiles: Boolean, color: (C) -> Int) =
            MixSkin(name, IntArray(C.entries.size) { color(C.entries[it]) }, tiles)

        val presets: List<MixSkin> by lazy {
            listOf(
                amoled("Black + green", 0xFF25FF57.toInt()),
                amoled("Black + cyan", 0xFF18E0FF.toInt()),
                amoled("Black + blue", 0xFF4C9BFF.toInt()),
                amoled("Black + purple", 0xFFB57BFF.toInt()),
                amoled("Black + pink", 0xFFFF5CA8.toInt()),
                amoled("Black + red", 0xFFFF4D4D.toInt()),
                amoled("Black + orange", 0xFFFF9A3D.toInt()),
                amoled("Black + yellow", 0xFFFFE14D.toInt()),
                amoled("Black + white", 0xFFE6E6E6.toInt()),
                dark("Dark blue", 0xFF42A5F5.toInt()),
                dark("Dark teal", 0xFF26A69A.toInt()),
                light("Light blue", 0xFF1E88E5.toInt()),
                light("Light green", 0xFF2E9E5B.toInt()),
            )
        }

        fun fromJson(o: JSONObject): MixSkin {
            val base = presets.first()
            return MixSkin(
                o.optString("name", "Skin"),
                IntArray(C.entries.size) { i ->
                    val c = C.entries[i]
                    runCatching { Color.parseColor(o.getString(c.name)) }.getOrElse { base[c] }
                },
                o.optBoolean("tiles"), o.optBoolean("custom", true),
            )
        }

        private var cached: MixSkin? = null

        val current: MixSkin
            get() = cached ?: run {
                val s = MixPrefs.skinJson
                (if (s.isEmpty()) null else runCatching { fromJson(JSONObject(s)) }.getOrNull() ?: presets.find { it.name == s })
                    ?: presets.first()
            }.also { cached = it }

        fun use(skin: MixSkin) {
            cached = skin
            MixPrefs.skinJson = skin.toJson().toString()
        }

        fun reload() {
            cached = null
        }

        fun saved(): List<MixSkin> = runCatching {
            val a = JSONArray(MixPrefs.customSkins)
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        fun save(skin: MixSkin) {
            val list = saved().filter { it.name != skin.name } + skin
            MixPrefs.customSkins = JSONArray(list.map { it.toJson() }).toString()
        }

        fun remove(name: String) {
            MixPrefs.customSkins = JSONArray(saved().filter { it.name != name }.map { it.toJson() }).toString()
        }
    }
}

/** Short way to a colour of the skin in use. */
internal fun mc(c: C): Int = MixSkin.current[c]
