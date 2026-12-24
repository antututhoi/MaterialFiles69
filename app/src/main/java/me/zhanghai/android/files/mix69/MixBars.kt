package me.zhanghai.android.files.mix69

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.PickOptions
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.navigation.BookmarkDirectories
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/** The row with tools (or actions while something is marked) and the row with the title. */
class MixBars(private val s: MixFragment) {
    private val context: Context = s.ctx

    // ---- title row
    val titleRow = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(mc(C.TITLE_BAR))
    }
    private val lead = context.barButton(R.drawable.mix_ic_menu, "Bookmarks", mc(C.TITLE_ICON), 22f) { onLead() }
    private val title: TextView = context.mixText("", 14.5f, mc(C.TITLE_TEXT), true).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }
    private val line2: TextView = context.mixText("", 11f, mc(C.TITLE_DIM), false)
    private val mark = context.iconView(R.drawable.mix_ic_bookmark, mc(C.TITLE_DIM), 10f)
    private val arrow = context.iconView(R.drawable.mix_ic_arrow_drop_down, mc(C.TITLE_ICON), 22f)
    private val actionsInTitle = LinearLayout(context)
    private val clip = context.barButton(
        R.drawable.mix_ic_assignment, "Tasks", mc(C.TITLE_ICON), 22f, { taskList(it) },
    ) { if (MixPrefs.tapToExecute) runTask(it) else taskList(it) }
    private val more = context.barButton(R.drawable.mix_ic_more_vert, "Menu", mc(C.TITLE_ICON), 22f) { onMore(it) }

    // ---- tool row: buttons, or the search bar, or the chooser bar
    val toolRow = FrameLayout(context).apply { setBackgroundColor(mc(C.TOOL_BAR)) }
    private val tools = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val searchBar = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
    }
    private val pickBar = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
    }
    private lateinit var word: EditText
    private var nameEdit: EditText? = null
    val searchOpen get() = searchBar.visibility == View.VISIBLE

    init {
        titleRow.addView(lead, lp(context.dp(55), MATCH))
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(mark, lp(context.dp(10), context.dp(10)).apply { marginEnd = context.dp(4) })
                addView(line2)
            }, lp(WRAP, WRAP).apply { topMargin = context.dp(1) })
        }
        val block = object : LinearLayout(context) {
            // the text takes what it needs, the little triangle sits right behind it
            override fun onMeasure(w: Int, h: Int) {
                texts.layoutParams = (texts.layoutParams as LayoutParams).apply { width = WRAP }
                val max = MeasureSpec.getSize(w)
                texts.measure(MeasureSpec.makeMeasureSpec((max - dp(26)).coerceAtLeast(0), MeasureSpec.AT_MOST), h)
                (texts.layoutParams as LayoutParams).width = texts.measuredWidth
                super.onMeasure(w, h)
            }
        }.apply {
            gravity = Gravity.CENTER_VERTICAL
            background = pressBg(mc(C.TOOL_PRESSED))
            addView(texts, lp(WRAP, MATCH))
            addView(arrow, lp(dp(22), dp(22)).apply { marginStart = dp(3) })
            contentDescription = "Path menu"
            setOnClickListener { if (s.tab.marks.isNotEmpty()) MixMenus.select(s, it) else MixMenus.title(s, it) }
        }
        titleRow.addView(block, lp(0, MATCH, 1f))
        titleRow.addView(actionsInTitle, lp(WRAP, MATCH))
        titleRow.addView(clip, lp(context.dp(48), MATCH))
        titleRow.addView(more, lp(context.dp(50), MATCH))
        toolRow.addView(tools, FrameLayout.LayoutParams(MATCH, context.dp(46)))
        toolRow.addView(searchBar, FrameLayout.LayoutParams(MATCH, context.dp(46)))
        toolRow.addView(pickBar, FrameLayout.LayoutParams(MATCH, WRAP))
        buildSearch()
    }

    private fun onLead() {
        when {
            s.tab.marks.isNotEmpty() -> s.pane?.clearMarks()
            else -> s.openSide()
        }
    }

    private fun onMore(v: View) = if (s.tab.marks.isNotEmpty()) MixMenus.actions(s, v) else MixMenus.main(s, v)

    private fun taskList(v: View) = MixTasks.popup(v, MixPlace.path(s.tab.place)) { s.showJobs() }

    private fun runTask(v: View) {
        val t = MixTasks.list.lastOrNull()
        val to = MixPlace.path(s.tab.place)
        when {
            t == null -> s.showJobs()
            to == null || !MixPlace.isFolder(s.tab.place) -> s.say("Open the folder where the files should go")
            else -> MixTasks.run(t, to, context)
        }
    }

    // ------------------------------------------------------------------ search bar

    private fun buildSearch() {
        searchBar.addView(context.barButton(R.drawable.mix_ic_close, "Close", mc(C.TOOL_ICON), 21f) { closeSearch(true) }, lp(context.dp(48), MATCH))
        searchBar.addView(context.barButton(R.drawable.mix_ic_tune, "Options", mc(C.TOOL_ICON), 21f) { v ->
            MixPopup.show(v, MixMatch.modes.mapIndexed { i, t ->
                MixItem(t, radio = MixPrefs.filterMode == i) {
                    MixPrefs.filterMode = i
                    hint()
                    s.pane?.apply()
                }
            })
        }, lp(context.dp(42), MATCH))
        word = EditText(context).apply {
            background = null
            setTextColor(mc(C.TEXT))
            setHintTextColor(mc(C.DIM))
            textSize = 14f * MixPrefs.textScale / 100f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(context.dp(6), 0, context.dp(6), 0)
            highlightColor = mc(C.ACCENT) and 0x00FFFFFF or 0x66000000
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(t: Editable?) {
                    if (!searchOpen) return
                    s.tab.filter = t.toString()
                    s.pane?.apply()
                }
            })
            setOnEditorActionListener { _, _, _ ->
                deep()
                true
            }
        }
        searchBar.addView(word, lp(0, MATCH, 1f))
        searchBar.addView(context.barButton(R.drawable.mix_ic_keyboard_return, "Search recursively", mc(C.TOOL_ICON), 21f) { deep() }, lp(context.dp(52), MATCH))
    }

    private fun hint() {
        word.hint = "Type to filter (${MixMatch.modes[MixPrefs.filterMode.coerceIn(0, 4)]})"
    }

    private fun deep() {
        val t = word.text.toString()
        hideKeyboard()
        MixSearch.show(s, t)
    }

    fun openSearch() {
        if (s.tab.query != null) {
            MixSearch.show(s, MixQuery.parse(s.tab.query!!)?.text.orEmpty())
            return
        }
        hint()
        toolRow.visibility = View.VISIBLE
        searchBar.visibility = View.VISIBLE
        tools.visibility = View.INVISIBLE
        word.setText(s.tab.filter)
        word.setSelection(word.text.length)
        word.requestFocus()
        word.postDelayed({ (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(word, 0) }, 120)
    }

    private fun hideKeyboard() =
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(titleRow.windowToken, 0)

    fun closeSearch(clear: Boolean = true) {
        if (!searchOpen) return
        hideKeyboard()
        searchBar.visibility = View.GONE
        tools.visibility = View.VISIBLE
        if (clear && s.tab.filter.isNotEmpty()) {
            s.tab.filter = ""
            s.pane?.apply()
        }
        render()
    }

    // ------------------------------------------------------------------ drawing

    private var toolKey = ""

    fun render() {
        val t = s.tab
        val marked = t.marks.size
        val pane = s.pane
        val pick = s.pick
        // ---- title
        if (marked > 0) {
            lead.setImageDrawable(context.mixIcon(R.drawable.mix_ic_check, mc(C.TITLE_ICON)))
            lead.contentDescription = "Cancel the selection"
            title.text = if (marked == 1) "1 item selected" else "$marked items selected"
            line2.text = MixFormat.size(t.marks.values.sumOf { if (it.attributes.isDirectory) MixFolder.cached(it)?.size?.coerceAtLeast(0) ?: 0L else it.attributes.size() })
            mark.visibility = View.GONE
        } else {
            lead.setImageDrawable(context.mixIcon(R.drawable.mix_ic_menu, mc(C.TITLE_ICON)))
            lead.contentDescription = "Bookmarks"
            val path = MixPlace.path(t.place)
            title.text = when {
                t.query != null -> "Search: " + MixQuery.label(t.query!!)
                path != null -> MixPlace.long(path)
                else -> MixPlace.title(t.place)
            }
            val n = pane?.shown?.size ?: 0
            val dirs = pane?.shown?.count { it.attributes.isDirectory } ?: 0
            line2.text = pane?.pageSummary ?: when {
                pane == null -> ""
                pane.error != null && n == 0 -> pane.error
                pane.loading && n == 0 -> if (t.query != null) "Searching…" else "Loading…"
                else -> MixFormat.count(dirs, n - dirs) + if (pane.loading && t.query != null) " …" else ""
            }.let { if (t.isFiltered && t.query == null) "$it  (filter)" else it }
            mark.visibility = if (isBookmark(t.place)) View.VISIBLE else View.GONE
        }
        arrow.visibility = View.VISIBLE
        clip.visibility = if (pick == null && (MixTasks.list.isNotEmpty() || MixJobs.running.isNotEmpty())) View.VISIBLE else View.GONE
        clip.alpha = if (MixTasks.list.isEmpty()) .55f else 1f
        // ---- tools / actions
        if (pick != null) {
            pickRow(pick)
            return
        }
        val split = MixPrefs.splitBar || MixPrefs.toolBar
        val key = if (marked > 0) "a" + MixPrefs.str("buttons") + split else "t" + MixStore.mode(t.place) + MixStore.order(t.place) + MixPrefs.str("buttons") + s.showHidden + MixPrefs.toolBar
        if (key != toolKey) {
            toolKey = key
            tools.removeAllViews()
            actionsInTitle.removeAllViews()
            if (marked > 0) {
                val defs = MixButtons.active(MixButtons.ACTION)
                if (split) fill(tools, defs.map { d -> Button(d.icon, d.title, { MixMenus.runAction(s, d.id, it) }, if (d.id == "delete") { _ -> MixOps.delete(s, true) } else null) })
                else defs.take(4).forEach { d -> actionsInTitle.addView(context.barButton(d.icon, d.title, mc(C.TITLE_ICON), 21f) { MixMenus.runAction(s, d.id, it) }, lp(context.dp(42), MATCH)) }
            } else if (MixPrefs.toolBar) {
                fill(tools, MixButtons.active(MixButtons.TOOL).map { d ->
                    val icon = when (d.id) {
                        "sort" -> MixStore.order(t.place).icon
                        "view" -> MixStore.mode(t.place).icon
                        "hidden" -> if (s.showHidden) R.drawable.mix_ic_visibility else R.drawable.mix_ic_visibility_off
                        else -> d.icon
                    }
                    Button(icon, d.title, { MixMenus.runTool(s, d.id, it) })
                })
            }
        }
        val show = searchOpen || (marked > 0 && split) || MixPrefs.toolBar
        toolRow.visibility = if (show) View.VISIBLE else View.GONE
        if (searchOpen && marked > 0) {
            // marking while filtering: the words stay, the action buttons come up
            hideKeyboard()
            searchBar.visibility = View.GONE
            tools.visibility = View.VISIBLE
        }
    }

    private fun isBookmark(place: String): Boolean {
        val p = MixPlace.path(place) ?: return false
        return Settings.BOOKMARK_DIRECTORIES.valueCompat.any { it.path == p }
    }

    private class Button(@DrawableRes val icon: Int, val name: String, val onClick: (View) -> Unit, val onLong: ((View) -> Unit)? = null)

    /** The buttons share the width; when there are too many the row can be pushed sideways. */
    private fun fill(row: LinearLayout, buttons: List<Button>) {
        val fits = context.resources.displayMetrics.widthPixels / context.dp(46)
        val wide = buttons.size > fits
        val holder = if (wide) LinearLayout(context) else row
        for (b in buttons) {
            val v = context.barButton(b.icon, b.name, mc(C.TOOL_ICON), 22f, b.onLong) { b.onClick(it) }
            holder.addView(v, if (wide) lp(context.dp(56), context.dp(46)) else lp(0, MATCH, 1f))
        }
        if (wide) row.addView(context.strip(holder), lp(MATCH, MATCH))
    }

    // ------------------------------------------------------------------ choosing for another app

    private var pickKey = ""
    private fun pickRow(p: PickOptions) {
        clip.visibility = View.GONE
        tools.visibility = View.GONE
        pickBar.visibility = View.VISIBLE
        toolRow.visibility = View.VISIBLE
        val n = s.tab.marks.size
        val folder = MixPlace.path(s.tab.place)
        val can = folder != null && MixPlace.isFolder(s.tab.place)
        val key = "${p.mode}$n$can${if (p.mode == PickOptions.Mode.OPEN_DIRECTORY) s.tab.place else ""}"
        if (p.mode == PickOptions.Mode.CREATE_FILE) nameEdit?.let { e -> if (s.state.pickName != null && e.text.toString() != s.state.pickName && !e.hasFocus()) e.setText(s.state.pickName) }
        if (key == pickKey) return
        pickKey = key
        pickBar.removeAllViews()
        pickBar.setPadding(context.dp(10), context.dp(5), context.dp(8), context.dp(5))
        fun button(t: String, on: Boolean = true, f: () -> Unit) = pickBar.addView(
            context.mixButton(t) { if (on) f() }.apply { alpha = if (on) 1f else .4f }, lp(WRAP, context.dp(38)).apply { marginStart = context.dp(10) },
        )
        when (p.mode) {
            PickOptions.Mode.CREATE_FILE -> {
                val f = MixField(context, "", s.state.pickName.orEmpty(), hint = "File name")
                nameEdit = f.edit
                f.edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun afterTextChanged(t: Editable?) {
                        s.state.pickName = t.toString()
                    }
                })
                pickBar.addView(f, lp(0, WRAP, 1f))
                button("Cancel") { s.requireActivity().finish() }
                button("Save", can) {
                    val name = s.state.pickName.orEmpty().trim()
                    when {
                        name.isEmpty() || name.contains('/') -> s.say("This name can't be used")
                        s.taken(name) -> context.ask("Replace?", "There is already a file named \"$name\".", "Replace") { s.deliver(listOf(folder!!.resolve(name))) }
                        else -> s.deliver(listOf(folder!!.resolve(name)))
                    }
                }
            }
            PickOptions.Mode.OPEN_DIRECTORY -> {
                pickBar.addView(context.mixText(if (can) "Use \"${folder!!.let { MixStorage.rootName(it) ?: it.name }}\"" else "Open a folder", 13f, mc(C.TEXT), true, 2), lp(0, WRAP, 1f))
                button("Cancel") { s.requireActivity().finish() }
                button("Select", can) { s.deliver(listOf(folder!!)) }
            }
            else -> {
                pickBar.addView(context.mixText(if (p.allowMultiple) "Choose files (hold one to mark more)" else "Choose a file", 13f, mc(C.TEXT), true, 2), lp(0, WRAP, 1f))
                button("Cancel") { s.requireActivity().finish() }
                if (n > 0) button("Open ($n)") { s.deliver(s.tab.marks.keys.toList()) }
            }
        }
    }

    @Suppress("unused")
    private val keep = listOf(BookmarkDirectories::class, ViewGroup::class)
}
