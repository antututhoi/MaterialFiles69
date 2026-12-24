package me.zhanghai.android.files.mix69

import android.content.Context
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.provider.linux.isLinuxPath
import org.json.JSONArray

/** The first page: storages, network places, categories and shortcuts. */
class MixHome(private val s: MixFragment, private val pane: MixPane) : MixPage {
    private val c: Context = s.ctx

    private class Item(val id: String, val title: String, val place: String, val icon: Int, val tile: Int, var detail: String, val storage: MixStorages.Item? = null)

    private var rows: List<Any> = emptyList()
    private val layout = GridLayoutManager(c, 1)
    private val adapter = Rows()
    private var closed = false
    override val view = RecyclerView(c).apply {
        layoutManager = layout
        adapter = this@MixHome.adapter
        overScrollMode = View.OVER_SCROLL_NEVER
        itemAnimator = null
        setBackgroundColor(mc(C.BG))
    }

    private val mode get() = MixStore.mode(MixPlace.HOME)

    override val summary: String get() = rows.count { it is Item }.let { if (it == 1) "One folder" else "$it folders" }

    init {
        layout.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (rows.getOrNull(position) is String) layout.spanCount else 1
        }
        relook()
    }

    override fun close() {
        closed = true
    }

    private fun columns(): Int {
        val w = (if (pane.view.width > 0) pane.view.width else c.resources.displayMetrics.widthPixels) / c.resources.displayMetrics.density
        return when (mode) {
            MixMode.GRID, MixMode.GALLERY -> (w / 105).toInt().coerceAtLeast(3)
            MixMode.WRAPPED -> (w / 185).toInt().coerceAtLeast(2)
            MixMode.DETAILED -> if (MixSkin.current.tiles) (w / 185).toInt().coerceAtLeast(2) else (w / 380).toInt().coerceAtLeast(1)
            else -> (w / 380).toInt().coerceAtLeast(1)
        }
    }

    override fun relook() {
        layout.spanCount = columns()
        val out = ArrayList<Any>()
        val st = MixStorages.all(c)
        fun item(i: MixStorages.Item) = Item(i.id, i.name, i.place, i.icon, i.tile, "", i)
        val local = st.filter { !it.network && it.place != "/" }
        val net = st.filter { it.network }
        if (local.isNotEmpty()) {
            out += "Storage"
            local.forEach { out += item(it) }
        }
        if (net.isNotEmpty()) {
            out += "Network"
            net.forEach { out += item(it) }
        }
        val gone = hidden()
        val cats = listOf(MixCategory.APP, MixCategory.AUDIO, MixCategory.DOCUMENT, MixCategory.IMAGE, MixCategory.RECENT, MixCategory.VIDEO).filter { it !in gone }
        if (cats.isNotEmpty()) {
            out += "Categories"
            for (id in cats) out += Item("cat:$id", MixCategory.title(id), MixPlace.ofCategory(id), MixCategory.icon(id), MixCategory.tile(id), detail(MixCategory.cachedStat(id)))
        }
        val own = shortcuts()
        if (own.isNotEmpty()) {
            out += "Shortcut"
            for (p in own) out += Item(
                "own:$p", MixPlace.title(p), p, if (MixSkin.current.tiles) R.drawable.mix_ic_bookmark else R.drawable.mix_ic_favorite, 0xFF0E9F9A.toInt(),
                MixPlace.path(p)?.toUserFriendlyString().orEmpty(),
            )
        }
        rows = out
        adapter.notifyDataSetChanged()
        numbers()
    }

    private fun detail(x: MixCategory.Stat?) = if (x == null) "" else if (x.count == 0) "N/A" else "${MixFormat.size(x.size)} | ${x.count}"

    /** Sizes and counts come in one after the other. */
    private fun numbers() {
        val items = rows.filterIsInstance<Item>()
        MixStat.background {
            for (i in items) {
                if (closed) break
                val t = when {
                    i.storage != null -> i.storage.space()?.let { "${MixFormat.size(it.used)} / ${MixFormat.size(it.total)}" } ?: i.storage.detail
                    i.id == "cat:" + MixCategory.APP -> MixApps.stat(c)
                    i.id.startsWith("cat:") -> detail(MixCategory.stat(c, i.id.removePrefix("cat:")))
                    else -> i.detail
                }
                if (t != i.detail) MixStat.ui {
                    i.detail = t
                    val at = rows.indexOf(i)
                    if (at >= 0 && !closed) adapter.notifyItemChanged(at)
                }
            }
        }
    }

    override fun reload() = relook()

    private fun open(i: Item) = if (i.storage != null) MixStorages.open(s, i.storage) else s.go(i.place)

    private fun held(v: View, i: Item) {
        val items = arrayListOf(MixItem("Open in new tab") { if (i.storage != null) MixStorages.open(s, i.storage, true) else s.addTab(i.place) })
        i.storage?.storage?.let { st -> items += MixItem("Edit") { MixWindows.launch(c, st.createEditIntent()) } }
        if (i.id.startsWith("own:")) items += MixItem("Remove") {
            save(shortcuts() - i.place)
            relook()
            s.render(false)
        }
        if (i.id.startsWith("cat:")) items += MixItem("Hide from Home") {
            MixPrefs.putStr("home_hidden", (hidden() + i.id.removePrefix("cat:")).joinToString(","))
            relook()
            s.render(false)
        }
        if (hidden().isNotEmpty()) items += MixItem("Show all categories") {
            MixPrefs.putStr("home_hidden", null)
            relook()
            s.render(false)
        }
        if (i.place.startsWith("/")) items += MixItem("Properties") { MixProps.show(s, Paths.get(i.place)) }
        MixPopup.show(v, items)
    }

    private inner class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)

    private inner class Rows : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is String) 1 else 0
        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder =
            if (type == 1) object : RecyclerView.ViewHolder(MixHead(c).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP); count.visibility = View.GONE }) {}
            else H(LinearLayout(c).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) })

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val x = rows[position]
            if (x is String) {
                (h.itemView as MixHead).title.text = x.uppercase()
                return
            }
            x as Item
            val r = (h as H).row
            r.removeAllViews()
            r.background = pressBg()
            r.contentDescription = x.title
            val tiles = MixSkin.current.tiles
            val icon = ImageView(c).apply { setImageDrawable(MixIcons.place(c, x.icon, x.tile)) }
            val grid = mode == MixMode.GRID || mode == MixMode.GALLERY
            if (grid) {
                r.orientation = LinearLayout.VERTICAL
                r.gravity = Gravity.CENTER_HORIZONTAL
                r.setPadding(c.dp(4), c.dp(13), c.dp(4), c.dp(11))
                r.addView(icon, lp(c.dp(if (tiles) 48 else 36), c.dp(if (tiles) 48 else 36)))
                r.addView(c.mixText(x.title, 12.5f, mc(C.TEXT), true), lp(WRAP, WRAP).apply { topMargin = c.dp(8) })
                r.addView(c.mixText(x.detail, 10f, mc(C.DIM)), lp(WRAP, WRAP))
            } else {
                val big = mode == MixMode.DETAILED || mode == MixMode.WRAPPED
                r.orientation = LinearLayout.HORIZONTAL
                r.gravity = Gravity.CENTER_VERTICAL
                r.minimumHeight = c.dp(if (big) 53 else 44)
                val size = c.dp(if (tiles) (if (big) 40 else 28) else if (big) 26 else 20)
                r.setPadding(c.dp(if (tiles) 16 else 17), 0, c.dp(8), 0)
                r.addView(icon, lp(size, size))
                r.addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(c.mixText(x.title, 13.5f, mc(C.TEXT), true))
                    if (big && x.detail.isNotEmpty()) addView(c.mixText(x.detail, 11f, mc(C.DIM)), lp(WRAP, WRAP).apply { topMargin = c.dp(2) })
                }, lp(0, WRAP, 1f).apply { marginStart = c.dp(if (tiles) 10 else 14) })
            }
            r.setOnClickListener { open(x) }
            r.setOnLongClickListener {
                held(it, x)
                true
            }
        }
    }

    companion object {
        private fun hidden(): Set<String> = MixPrefs.str("home_hidden").split(',').filter { it.isNotEmpty() }.toSet()

        fun shortcuts(): List<String> {
            val saved = MixPrefs.str("home_shortcuts")
            if (saved.isEmpty()) {
                @Suppress("DEPRECATION")
                return listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_DOWNLOADS).map { Environment.getExternalStoragePublicDirectory(it).path }
            }
            return runCatching {
                val a = JSONArray(saved)
                (0 until a.length()).map { a.getString(it) }
            }.getOrDefault(emptyList())
        }

        private fun save(l: List<String>) = MixPrefs.putStr("home_shortcuts", JSONArray(l).toString())

        fun addShortcut(p: Path) {
            val place = if (p.isLinuxPath) p.toString() else MixPlace.of(p)
            val l = shortcuts()
            if (place !in l) save(l + place)
        }
    }
}
