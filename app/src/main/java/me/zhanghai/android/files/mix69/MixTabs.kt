package me.zhanghai.android.files.mix69

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import me.zhanghai.android.files.R
import org.json.JSONArray
import org.json.JSONObject

/** One tab: where it is and where it has been. */
class MixTab(var place: String) {
    val history = ArrayList<String>()

    /** scroll position per place */
    val scroll = HashMap<String, android.os.Parcelable?>()

    fun push() {
        if (history.lastOrNull() != place) history.add(place)
        if (history.size > 80) history.removeAt(0)
    }
}

/** The open tabs, remembered between starts. */
class MixTabList {
    val list = ArrayList<MixTab>()
    var active = 0
        set(v) {
            field = v.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        }
    val current: MixTab get() = list[active]

    fun load() {
        list.clear()
        runCatching {
            val o = JSONObject(MixPrefs.str("tabs", "{}"))
            val a = o.optJSONArray("places") ?: JSONArray()
            for (i in 0 until a.length()) list.add(MixTab(a.getString(i)))
            active = o.optInt("active")
        }
        if (list.isEmpty()) reset()
    }

    fun save() = MixPrefs.putStr("tabs", toJson())

    private fun toJson() = JSONObject().put("places", JSONArray(list.map { it.place })).put("active", active).toString()

    /** "Save tabs…": these tabs come back with "Reset tabs". */
    fun saveAsDefault() = MixPrefs.putStr("tabs_default", toJson())

    fun setDefault(place: String) =
        MixPrefs.putStr("tabs_default", JSONObject().put("places", JSONArray(listOf(place))).put("active", 0).toString())

    fun reset() {
        list.clear()
        runCatching {
            val o = JSONObject(MixPrefs.str("tabs_default", "{}"))
            val a = o.optJSONArray("places") ?: JSONArray()
            for (i in 0 until a.length()) list.add(MixTab(a.getString(i)))
            active = o.optInt("active")
        }
        if (list.isEmpty()) list.add(MixTab(home))
        active = active
    }

    companion object {
        /** What the "home" button opens ("Set as home"). */
        var home: String
            get() = MixPrefs.str("home_place", MixPlace.HOME)
            set(v) = MixPrefs.putStr("home_place", v)
    }
}

/** The row of tabs: menu arrow, then the tabs with a line under the open one. */
class MixTabBar(
    context: Context,
    private val onMenu: (View) -> Unit,
    private val onTab: (Int) -> Unit,
    private val onTabLong: (View, Int) -> Unit,
    private val onClose: (Int) -> Unit,
) : LinearLayout(context) {
    private val row = LinearLayout(context)
    private val scroll: HorizontalScrollView = context.strip(row)

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(mc(C.TAB_BAR))
        addView(
            context.barButton(R.drawable.mix_ic_expand_more, "Tab menu", mc(C.TAB_LINE), 22f) { onMenu(it) },
            lp(dp(46), MATCH),
        )
        addView(scroll, lp(0, MATCH, 1f))
    }

    fun render(tabs: MixTabList) {
        row.removeAllViews()
        val showClose = MixPrefs.tabClose && tabs.list.size > 1
        tabs.list.forEachIndexed { i, tab ->
            val open = i == tabs.active
            val cell = LinearLayout(context).apply {
                orientation = VERTICAL
                minimumWidth = dp(92)
                background = pressBg()
                addView(
                    LinearLayout(context).apply {
                        gravity = Gravity.CENTER
                        setPadding(dp(14), 0, dp(if (showClose) 2 else 14), 0)
                        addView(context.mixText(MixPlace.title(tab.place), 13f, mc(C.TAB_TEXT), true).apply {
                            maxWidth = dp(170)
                            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                            alpha = if (open) 1f else .55f
                            if (!open) typeface = Typeface.DEFAULT
                        })
                        if (showClose) {
                            addView(context.iconView(R.drawable.mix_ic_close, mc(C.TAB_TEXT), 13f, 28f).apply {
                                alpha = if (open) .9f else .45f
                                contentDescription = "Close tab"
                                background = pressBg()
                                setOnClickListener { onClose(i) }
                            })
                        }
                    },
                    lp(MATCH, 0, 1f),
                )
                addView(View(context).apply { setBackgroundColor(if (open) mc(C.TAB_LINE) else 0) }, lp(MATCH, dp(3)))
                contentDescription = MixPlace.title(tab.place) + if (open) " (open tab)" else ""
                setOnClickListener { if (open) onTabLong(it, i) else onTab(i) }
                setOnLongClickListener {
                    onTabLong(it, i)
                    true
                }
            }
            row.addView(cell, lp(WRAP, MATCH))
        }
        scroll.post {
            val v = row.getChildAt(tabs.active) ?: return@post
            val x = (v.left + v.width / 2 - scroll.width / 2).coerceAtLeast(0)
            if (MixPrefs.animations) scroll.smoothScrollTo(x, 0) else scroll.scrollTo(x, 0)
        }
    }
}

/** The path line: back, home, folders, how full the storage is, and "…" with more. */
class MixPathBar(
    context: Context,
    private val onBack: () -> Unit,
    private val onHome: () -> Unit,
    private val onCrumb: (String) -> Unit,
    private val onCrumbLong: (View, String) -> Unit,
    private val onMore: (View) -> Unit,
) : LinearLayout(context) {
    private val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val scroll: HorizontalScrollView = context.strip(row)
    private val back = context.barButton(R.drawable.mix_ic_back_triangle, "Back", mc(C.PATH_DIM), 13f) { onBack() }

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(mc(C.BG))
        addView(back, lp(dp(42), MATCH))
        addView(scroll, lp(0, MATCH, 1f))
        addView(context.barButton(R.drawable.mix_ic_more_horiz, "Menu", mc(C.PATH_DIM), 20f) { onMore(it) }, lp(dp(42), MATCH))
    }

    private fun crumb(text: String, current: Boolean): View = context.mixText(text, 11.5f, mc(if (current) C.PATH_TEXT else C.PATH_DIM), true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(6), 0, dp(6), 0)
        background = pressBg()
    }

    private fun arrow(): View = context.mixText("»", 12f, mc(C.PATH_TEXT), true).apply { setPadding(dp(3), 0, dp(3), 0); gravity = Gravity.CENTER }

    /** [crumbs]: place to title; the last one is the open folder. */
    fun render(homeOnly: Boolean, crumbs: List<Pair<String, String>>, usage: String?, canGoBack: Boolean) {
        back.setImageDrawable(context.mixIcon(R.drawable.mix_ic_back_triangle, mc(if (canGoBack) C.PATH_TEXT else C.PATH_DIM)))
        row.removeAllViews()
        row.addView(
            context.iconView(R.drawable.mix_ic_home, mc(if (homeOnly || crumbs.isEmpty()) C.PATH_TEXT else C.PATH_DIM), 15f, 30f).apply {
                contentDescription = "Home"
                background = pressBg()
                setOnClickListener { onHome() }
            },
            lp(dp(30), MATCH),
        )
        crumbs.forEachIndexed { i, (place, title) ->
            row.addView(arrow(), lp(WRAP, MATCH))
            row.addView(crumb(title.uppercase(), i == crumbs.size - 1).apply {
                contentDescription = "Path $title"
                setOnClickListener { onCrumb(place) }
                setOnLongClickListener {
                    onCrumbLong(it, place)
                    true
                }
            }, lp(WRAP, MATCH))
        }
        usage?.let { row.addView(crumb(it, true), lp(WRAP, MATCH)) }
        toEnd()
    }

    /** Categories: ALL • JPG • PNG … */
    fun renderChips(chips: List<String>, selected: String, canGoBack: Boolean, onChip: (String) -> Unit) {
        back.setImageDrawable(context.mixIcon(R.drawable.mix_ic_back_triangle, mc(if (canGoBack) C.PATH_TEXT else C.PATH_DIM)))
        row.removeAllViews()
        var sel: View? = null
        chips.forEachIndexed { i, c ->
            if (i > 0) row.addView(context.mixText("•", 11f, mc(C.PATH_DIM), true).apply { gravity = Gravity.CENTER }, lp(WRAP, MATCH))
            val v = crumb(c.uppercase(), c == selected).apply {
                setPadding(dp(8), 0, dp(8), 0)
                setOnClickListener { onChip(c) }
            }
            if (c == selected) sel = v
            row.addView(v, lp(WRAP, MATCH))
        }
        scroll.post { sel?.let { scroll.scrollTo((it.left - dp(60)).coerceAtLeast(0), 0) } }
    }

    private fun toEnd() = scroll.post { scroll.fullScroll(FOCUS_RIGHT) }
}
