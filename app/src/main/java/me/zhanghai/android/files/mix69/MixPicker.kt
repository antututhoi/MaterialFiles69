package me.zhanghai.android.files.mix69

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/** "Path" window: a storage at the top, folders below, CANCEL and SELECT. */
object MixPicker {
    fun show(c: Context, title: String, start: Path?, onPick: (Path) -> Unit) {
        val first = start ?: MixPrefs.str("picker_last").ifEmpty { null }?.let { MixPlace.path(it) } ?: Paths.get("/storage/emulated/0")
        MixDialog(c, title, wide = true).apply {
            var now: Path = first
            val storage = c.mixText("", 13.5f, mc(C.POPUP_TEXT), true)
            val where = c.mixText("", 11.5f, mc(C.DIM), true, 2).apply { ellipsize = TextUtils.TruncateAt.START }
            val folders = ArrayList<Path?>()
            class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)

            lateinit var open: (Path) -> Unit
            val rv = RecyclerView(c).apply {
                layoutManager = LinearLayoutManager(c)
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val adapter = object : RecyclerView.Adapter<H>() {
                override fun getItemCount() = folders.size
                override fun onCreateViewHolder(parent: ViewGroup, type: Int) = H(LinearLayout(c).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = pressBg()
                    layoutParams = RecyclerView.LayoutParams(MATCH, c.dp(40))
                })

                override fun onBindViewHolder(h: H, i: Int) {
                    val p = folders[i]
                    h.row.removeAllViews()
                    h.row.addView(c.iconView(if (p == null) R.drawable.mix_ic_arrow_upward else R.drawable.mix_ic_folder, mc(if (p == null) C.ACCENT else C.FOLDER), 23f))
                    h.row.addView(c.mixText(p?.name ?: "..", 13.5f, mc(C.POPUP_TEXT), true), lp(0, WRAP, 1f).apply { marginStart = c.dp(13) })
                    h.row.setOnClickListener { if (p == null) now.parent?.let { open(it) } else open(p) }
                }
            }
            rv.adapter = adapter
            open = { p ->
                MixStat.load({
                    val hidden = Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat
                    Files.newDirectoryStream(p).use { d -> d.filter { Files.isDirectory(it) && (hidden || !it.name.startsWith(".")) } }.sortedBy { it.name.lowercase() }
                }) { list ->
                    if (list == null) c.say("This folder can't be opened") else {
                        now = p
                        folders.clear()
                        if (MixStorage.rootName(p) == null && p.parent != null) folders.add(null)
                        folders.addAll(list)
                        adapter.notifyDataSetChanged()
                        rv.scrollToPosition(0)
                        storage.text = MixStorage.rootOf(p)?.second ?: "/"
                        where.text = p.toUserFriendlyString()
                    }
                }
            }
            add(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = pressBg()
                addView(storage, lp(0, WRAP, 1f))
                addView(c.iconView(R.drawable.mix_ic_arrow_drop_down, mc(C.ACCENT), 23f))
                setOnClickListener { v ->
                    val items = MixStorages.all(c).filter { it.place.isNotEmpty() }.map { st -> MixItem(st.name, st.icon) { MixPlace.path(st.place)?.let { open(it) } } } +
                        Settings.BOOKMARK_DIRECTORIES.valueCompat.map { b -> MixItem(b.name, R.drawable.mix_ic_favorite) { open(b.path) } }
                    MixPopup.show(v, items)
                }
            }, c.dp(38))
            add(where, top = 2f)
            val root = scroll.parent as LinearLayout
            (scroll.layoutParams as LinearLayout.LayoutParams).apply {
                height = WRAP
                weight = 0f
            }
            root.addView(rv, 2, lp(MATCH, (c.resources.displayMetrics.heightPixels * .52f).toInt()).apply { topMargin = c.dp(4) })
            button("New folder", keep = true) {
                c.askText("Folder", "Enter The Name", "New folder", "Add") { n ->
                    MixStat.load({ now.resolve(n.trim()).also { Files.createDirectories(it) } }) { p -> if (p == null) c.say("The folder could not be made here") else open(p) }
                }
            }
            button("Cancel")
            button("Select") {
                MixPrefs.putStr("picker_last", MixPlace.of(now))
                onPick(now)
            }
            open(first)
            where.text = first.toUserFriendlyString()
            show()
        }
    }
}
