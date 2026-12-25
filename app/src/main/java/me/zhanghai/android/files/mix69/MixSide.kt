package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java8.nio.file.Files
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.navigation.BookmarkDirectories
import me.zhanghai.android.files.navigation.BookmarkDirectory
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.Storages
import me.zhanghai.android.files.util.valueCompat
import org.json.JSONArray
import org.json.JSONObject

/** The side panel: Bookmarks (storages, sections, own folders, bin) and History. */
class MixSide(private val s: MixFragment) : LinearLayout(s.ctx) {
    private val c: Context get() = context
    private val list = RecyclerView(context)
    private val header = LinearLayout(context)
    private val topSpace = View(context)
    private val bottomSpace = View(context)
    private lateinit var title: TextView
    private lateinit var menu: ImageView
    private var history = false
    private var fresh = false

    /** One line of the panel. */
    private class Entry(val kind: String, val id: String) {
        var title = ""
        var folded = false
        var place = ""
        var icon = 0
        var tile = 0
        var detail = ""
        var storage: MixStorages.Item? = null
        var bookmark: BookmarkDirectory? = null
        var space: MixStorage.Space? = null
    }

    private var all: List<Entry> = emptyList()
    private var rows: ArrayList<Entry> = ArrayList()
    private val adapter = Rows()
    private lateinit var touch: ItemTouchHelper

    init {
        orientation = VERTICAL
        isClickable = true
        list.adapter = adapter
        list.layoutManager = LinearLayoutManager(context)
        list.overScrollMode = OVER_SCROLL_NEVER
        list.itemAnimator = null
        touch = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled() = false
            override fun onSwiped(h: RecyclerView.ViewHolder, d: Int) = Unit
            override fun onMove(rv: RecyclerView, a: RecyclerView.ViewHolder, b: RecyclerView.ViewHolder): Boolean {
                val i = a.bindingAdapterPosition
                val j = b.bindingAdapterPosition
                if (i < 0 || j < 0) return false
                rows.add(j, rows.removeAt(i))
                adapter.notifyItemMoved(i, j)
                return true
            }

            override fun clearView(rv: RecyclerView, h: RecyclerView.ViewHolder) {
                super.clearView(rv, h)
                keepOrder()
            }
        })
        touch.attachToRecyclerView(list)
    }

    fun build() {
        removeAllViews()
        setBackgroundColor(mc(C.BG))
        header.removeAllViews()
        header.gravity = Gravity.CENTER_VERTICAL
        header.setBackgroundColor(mc(C.TITLE_BAR))
        title = context.mixText("Bookmarks", 14.5f, mc(C.TITLE_TEXT), true)
        val block = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = pressBg(mc(C.TOOL_PRESSED))
            addView(context.iconView(R.drawable.mix_ic_arrow_drop_down, mc(C.TITLE_ICON), 22f, 48f))
            addView(title, lp(0, WRAP, 1f))
            contentDescription = "Bookmarks / History"
            setOnClickListener { if (MixPrefs.drawerHistory) show(!history) }
        }
        header.addView(block, lp(0, MATCH, 1f))
        menu = context.barButton(R.drawable.mix_ic_menu_down, "Menu", mc(C.TITLE_ICON), 21f) { if (history) clearHistory() else menu(it) }
        header.addView(menu, lp(dp(50), MATCH))
        val low = MixPrefs.bottomBar
        topSpace.setBackgroundColor(mc(if (low) C.BG else C.TITLE_BAR))
        bottomSpace.setBackgroundColor(mc(if (low) C.TITLE_BAR else C.BG))
        addView(topSpace, lp(MATCH, topSpace.layoutParams?.height ?: 0))
        if (!low) addView(header, lp(MATCH, dp(48)))
        addView(list, lp(MATCH, 0, 1f))
        if (low) addView(header, lp(MATCH, dp(49)))
        addView(bottomSpace, lp(MATCH, bottomSpace.layoutParams?.height ?: 0))
        (list.layoutManager as LinearLayoutManager).stackFromEnd = MixPrefs.drawerBottom
        if (MixPrefs.drawerFold) MixPrefs.putStr("side", foldAll())
        show(false)
    }

    fun pad(top: Int, bottom: Int, left: Int) {
        for ((v, h) in listOf(topSpace to top, bottomSpace to bottom)) {
            val p = v.layoutParams ?: continue
            if (p.height != h) {
                p.height = h
                v.layoutParams = p
            }
        }
        setPadding(left, 0, 0, 0)
    }

    /** Called while the panel comes in: free space and new storages are read again. */
    fun opened() {
        if (fresh) return
        fresh = true
        load()
    }

    fun closed() {
        fresh = false
        if (history) show(false)
    }

    private fun show(h: Boolean) {
        history = h
        title.text = if (h) "History" else "Bookmarks"
        menu.setImageDrawable(context.mixIcon(if (h) R.drawable.mix_ic_clear_all else R.drawable.mix_ic_menu_down, mc(C.TITLE_ICON)))
        menu.contentDescription = if (h) "Clear" else "Menu"
        load()
        list.scrollToPosition(if (MixPrefs.drawerBottom) (rows.size - 1).coerceAtLeast(0) else 0)
    }

    private fun clearHistory() {
        MixHistory.clear()
        load()
    }

    // ------------------------------------------------------------------ what is in it

    private fun load() {
        all = if (history) historyEntries() else bookmarkEntries()
        refold()
        if (!history) MixStat.load({ all.filter { it.storage != null }.map { it to it.storage!!.space() } }) { l ->
            l?.forEach { (e, sp) -> e.space = sp }
            adapter.notifyDataSetChanged()
        }
    }

    private fun refold() {
        rows = ArrayList()
        var hide = false
        for (e in all) {
            if (e.kind == "sec") {
                hide = e.folded
                rows.add(e)
            } else if (!hide) rows.add(e)
        }
        if (MixPrefs.drawerBottom) rows.reverse()
        adapter.notifyDataSetChanged()
    }

    private fun historyEntries() = MixHistory.list().map { p ->
        Entry("his", p).apply {
            place = p
            title = p.trimEnd('/').substringAfterLast('/').ifEmpty { p }
            detail = p
        }
    }

    private fun order(): ArrayList<JSONObject> = ArrayList<JSONObject>().apply {
        runCatching {
            val a = JSONArray(MixPrefs.str("side", "[]"))
            for (i in 0 until a.length()) add(a.getJSONObject(i))
        }
    }

    private fun foldAll() = JSONArray(order().onEach { if (it.optString("k") == "sec") it.put("f", true) }).toString()

    private fun bookmarkEntries(): List<Entry> {
        val storages = MixStorages.all(c)
        val marks = Settings.BOOKMARK_DIRECTORIES.valueCompat
        val out = ArrayList<Entry>()
        fun storage(i: MixStorages.Item) = Entry("st", i.id).apply {
            title = i.name
            place = i.place
            icon = i.icon
            tile = i.tile
            detail = i.detail
            storage = i
        }
        fun mark(b: BookmarkDirectory) = Entry("bm", b.id.toString()).apply {
            title = b.name
            place = MixPlace.of(b.path)
            icon = if (MixSkin.current.tiles) R.drawable.mix_ic_bookmark else R.drawable.mix_ic_favorite
            tile = 0xFF0E9F9A.toInt()
            detail = if (b.path.isLinuxPath) b.path.toString() else MixPlace.long(b.path)
            bookmark = b
        }
        fun cat(id: String) = Entry("cat", id).apply {
            title = MixCategory.title(id)
            place = MixPlace.ofCategory(id)
            icon = MixCategory.icon(id)
            tile = MixCategory.tile(id)
            detail = when (id) {
                MixCategory.ALL -> "Everything on the phone"
                MixCategory.RECENT -> "The newest files"
                MixCategory.APP -> "Installed apps"
                else -> "All of this kind"
            }
        }
        fun bin() = Entry("bin", "bin").apply {
            title = "Recycle bin"
            place = Mod69Bin.root.absolutePath
            icon = R.drawable.mix_ic_delete
            tile = 0xFF8E6B3A.toInt()
            detail = place
        }
        val order = order()
        for (o in order) {
            val id = o.optString("i")
            when (o.optString("k")) {
                "sec" -> out += Entry("sec", id).apply {
                    title = o.optString("t")
                    folded = o.optBoolean("f")
                }
                "st" -> storages.find { it.id == id }?.let { out += storage(it) }
                "bm" -> marks.find { it.id.toString() == id }?.let { out += mark(it) }
                "cat" -> out += cat(id)
                "bin" -> out += bin()
            }
        }
        // things that are new since the last time
        val gone = order.filter { it.optString("k") == "x" }.map { it.optString("i") }.toSet()
        for (i in storages) if (out.none { it.kind == "st" && it.id == i.id }) {
            val at = out.indexOfLast { it.kind == "st" } + 1
            out.add(if (at == 0 && order.isNotEmpty()) out.size else at, storage(i))
        }
        for (b in marks) if (out.none { it.kind == "bm" && it.id == b.id.toString() }) {
            val at = out.indexOfFirst { it.kind == "bin" }
            if (at >= 0) out.add(at, mark(b)) else out.add(mark(b))
        }
        // All Files and Recent stand between the own folders and the bin until they are moved or removed
        for (id in listOf(MixCategory.ALL, MixCategory.RECENT)) if (out.none { it.kind == "cat" && it.id == id } && "cat:$id" !in gone) {
            val at = out.indexOfFirst { it.kind == "bin" }
            if (at >= 0) out.add(at, cat(id)) else out.add(cat(id))
        }
        if (out.none { it.kind == "bin" } && "bin" !in gone) out += bin()
        return out
    }

    private fun removed(): List<String> = order().filter { it.optString("k") == "x" }.map { it.optString("i") }

    private fun store(l: List<Entry>, removed: List<String> = removed()) {
        val a = JSONArray(l.map { e ->
            JSONObject().put("k", e.kind).put("i", e.id).apply {
                if (e.kind == "sec") put("t", e.title).put("f", e.folded)
            }
        })
        removed.forEach { a.put(JSONObject().put("k", "x").put("i", it)) }
        MixPrefs.putStr("side", a.toString())
        all = l
    }

    /** After dragging: folded lines stay behind their section. */
    private fun keepOrder() {
        if (history) return
        val shown = if (MixPrefs.drawerBottom) rows.reversed() else rows.toList()
        val under = HashMap<Entry, List<Entry>>()
        var sec: Entry? = null
        for (e in all) if (e.kind == "sec") sec = e else if (sec?.folded == true) under[sec] = under[sec].orEmpty() + e
        val l = ArrayList<Entry>()
        for (e in shown) {
            l += e
            under[e]?.let { l += it }
        }
        store(l)
    }

    // ------------------------------------------------------------------ menus

    private fun menu(v: View) {
        val items = MixButtons.active(MixButtons.BOOKMARKS).map { d ->
            MixItem(d.title, center = d.id == "options") {
                when (d.id) {
                    "add_storage" -> MixStorages.addWindow(c)
                    "add_current" -> MixPlace.path(s.tab.place)?.let {
                        MixOps.bookmark(c, it)
                        load()
                    } ?: c.say("Open a folder first")
                    "create_section" -> c.askText("Create section", "Title", "Title", "Create") { t ->
                        store(listOf(Entry("sec", System.currentTimeMillis().toString()).apply { title = t.ifBlank { "Title" } }) + all)
                        load()
                    }
                    "reset" -> c.ask("Reset defaults", "Sections and your own order are removed. Folders and storages stay.", "Reset") {
                        MixPrefs.putStr("side", null)
                        load()
                    }
                    "remove_all" -> c.ask("Remove All", "All folders you added to the bookmarks are taken out of this list. The folders themselves stay.", "Remove") {
                        Settings.BOOKMARK_DIRECTORIES.putValue(emptyList())
                        load()
                    }
                    "export" -> export()
                    "options" -> options()
                }
            }
        }
        MixPopup.show(v, items, alignEnd = true)
    }

    private fun export() {
        val text = Settings.BOOKMARK_DIRECTORIES.valueCompat.joinToString("\n") { it.name + "\t" + it.path.toUserFriendlyString() }
        if (text.isEmpty()) {
            c.say("There are no bookmarks yet")
            return
        }
        MixWindows.launch(c, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_TITLE, "bookmarks.txt"), "Export"))
    }

    private fun options() = MixDialog(c, "Options").apply {
        check("Detailed", MixPrefs.drawerDetailed) { MixPrefs.drawerDetailed = it }
        check("Storage bars", MixPrefs.storageBars) { MixPrefs.storageBars = it }
        check("Reorder by icon", MixPrefs.drawerReorder, "Pull a line by its icon to move it") { MixPrefs.drawerReorder = it }
        check("History", MixPrefs.drawerHistory) { MixPrefs.drawerHistory = it }
        check("Reverse and pin the list from bottom", MixPrefs.drawerBottom) { MixPrefs.drawerBottom = it }
        check("Auto fold sections on startup", MixPrefs.drawerFold) { MixPrefs.drawerFold = it }
        dialog.setOnDismissListener {
            (list.layoutManager as LinearLayoutManager).stackFromEnd = MixPrefs.drawerBottom
            load()
        }
        show()
    }

    private fun open(e: Entry) {
        when (e.kind) {
            "sec" -> {
                e.folded = !e.folded
                store(all)
                refold()
            }
            "st" -> e.storage?.let { MixStorages.open(s, it) }
            "bin" -> {
                Mod69Bin.root.mkdirs()
                s.go(e.place)
            }
            "his" -> {
                val p = MixPlace.path(e.place) ?: return
                MixStat.load({ Files.isDirectory(p) }) { dir ->
                    if (dir == true) s.go(e.place) else p.parent?.let {
                        s.go(it)
                        s.pane?.reveal(p)
                    }
                }
            }
            else -> s.go(e.place)
        }
    }

    private fun held(v: View, e: Entry) {
        val items = ArrayList<MixItem>()
        if (e.kind != "sec") items += MixItem("Open in new tab") {
            s.closeSide()
            if (e.storage != null) MixStorages.open(s, e.storage!!, true) else s.addTab(e.place)
        }
        if (e.kind == "his") items += MixItem("Remove") {
            MixHistory.remove(e.place)
            load()
        }
        if (e.kind != "his") items += MixItem("Edit") { edit(e) }
        if (e.kind == "bm" || e.kind == "sec" || e.kind == "bin" || e.kind == "cat" || (e.storage?.storage != null && e.storage!!.network)) items += MixItem("Remove") { remove(e) }
        if (e.kind == "bin") items += MixItem("Empty") { c.ask("Empty the recycle bin", "Everything in the bin will be deleted for good.", "Empty") { Mod69Bin.emptyBin(c) } }
        if (e.place.startsWith("/")) {
            items += MixItem("Copy path") { MixWindows.copyText(c, e.place) }
            items += MixItem("Properties") { MixProps.show(s, Paths.get(e.place)) }
        }
        MixPopup.show(v, items)
    }

    private fun edit(e: Entry) {
        when (e.kind) {
            "st" -> e.storage?.storage?.let { MixWindows.launch(c, it.createEditIntent()) } ?: c.say("This storage is named by the phone")
            "bm" -> c.askText("Edit", "Name", e.title, "Save") { n ->
                e.bookmark?.let { BookmarkDirectories.replace(it.copy(customName = n.trim().ifEmpty { null })) }
                load()
            }
            "sec" -> c.askText("Section", "Title", e.title, "Save") { n ->
                e.title = n.ifBlank { "Title" }
                store(all)
                load()
            }
            else -> c.say("This line can't be changed")
        }
    }

    private fun remove(e: Entry) {
        when (e.kind) {
            "bm" -> {
                e.bookmark?.let { BookmarkDirectories.remove(it) }
                store(all.filter { it !== e })
                load()
            }
            "sec" -> {
                store(all.filter { it !== e })
                load()
            }
            "cat" -> {
                store(all.filter { it !== e }, removed() + "cat:${e.id}")
                load()
            }
            "bin" -> {
                store(all.filter { it !== e }, removed() + "bin")
                load()
            }
            "st" -> c.ask("Remove", "\"${e.title}\" is taken out of the app. Nothing on it is deleted.", "Remove") {
                e.storage?.storage?.let { Storages.remove(it) }
                postDelayed({ load() }, 200)
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    private inner class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)

    private inner class Rows : RecyclerView.Adapter<H>() {
        override fun getItemCount() = rows.size
        override fun onCreateViewHolder(parent: ViewGroup, type: Int) = H(LinearLayout(context).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) })

        @Suppress("ClickableViewAccessibility")
        override fun onBindViewHolder(h: H, i: Int) {
            val e = rows[i]
            val r = h.row
            r.removeAllViews()
            r.gravity = Gravity.CENTER_VERTICAL
            r.background = pressBg()
            r.setPadding(0, dp(5), dp(10), dp(5))
            r.contentDescription = e.title
            val tiles = MixSkin.current.tiles
            if (e.kind != "his") {
                val icon = ImageView(context).apply {
                    setImageDrawable(
                        if (e.kind == "sec") context.mixIcon(if (e.folded) R.drawable.mix_ic_chevron_right else R.drawable.mix_ic_expand_more, mc(C.ACCENT))
                        else MixIcons.place(context, e.icon, e.tile)
                    )
                    val p = dp(if (e.kind == "sec" || !tiles) 9 else 6)
                    setPadding(p + dp(4), p, p, p)
                    if (MixPrefs.drawerReorder) setOnTouchListener { _, ev ->
                        if (ev.actionMasked == MotionEvent.ACTION_MOVE && !history) {
                            touch.startDrag(h)
                        }
                        ev.actionMasked == MotionEvent.ACTION_DOWN
                    }
                    if (MixPrefs.drawerReorder) setOnClickListener { open(e) }
                }
                r.addView(icon, lp(dp(46), dp(40)))
            } else {
                r.addView(View(context), lp(dp(18), 1))
            }
            val texts = LinearLayout(context).apply {
                orientation = VERTICAL
                addView(context.mixText(e.title, 13f, mc(C.TEXT), true))
            }
            val sp = e.space
            if (sp != null && MixPrefs.storageBars) {
                texts.addView(LinearLayout(context).apply {
                    setBackgroundColor(mc(C.LINE))
                    weightSum = 100f
                    addView(View(context).apply { setBackgroundColor(mc(C.ACCENT)) }, lp(0, MATCH, sp.percent.toFloat()))
                }, lp(MATCH, dp(2)).apply { topMargin = dp(3) })
            }
            if (MixPrefs.drawerDetailed || e.kind == "his") {
                val more = listOfNotNull(sp?.let { "${MixFormat.size(it.total)},  ${MixFormat.size(it.free)} Free" }, e.detail.ifEmpty { null }).joinToString("\n")
                if (more.isNotEmpty()) texts.addView(
                    context.mixText(more, 10.5f, mc(C.DIM), false, if (e.kind == "his") 6 else 4), lp(MATCH, WRAP).apply { topMargin = dp(3) },
                )
            }
            r.minimumHeight = dp(if (e.kind == "sec") 44 else 42)
            r.addView(texts, lp(0, WRAP, 1f))
            r.setOnClickListener { open(e) }
            r.setOnLongClickListener {
                held(it, e)
                true
            }
        }
    }
}
