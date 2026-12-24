package me.zhanghai.android.files.mix69

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import org.json.JSONArray
import org.json.JSONObject

/** Settings > Buttons: which entries every bar and menu has, and in which order. */
object MixButtons {
    class Def(val id: String, val title: String, @DrawableRes val icon: Int = 0, val on: Boolean = true, val fixed: Boolean = false)

    class Menu(val key: String, val title: String, val items: List<Def>)

    const val MAIN = "main"
    const val NAVBAR = "navbar"
    const val TAB = "tab"
    const val TOOL = "tool"
    const val ACTION = "action"
    const val ACTION_MENU = "action_menu"
    const val ADD = "add"
    const val DOT = "dot"
    const val SORT = "sort"
    const val VIEW = "view"
    const val SELECT = "select"
    const val SERVERS = "servers"
    const val BOOKMARKS = "bookmarks"
    const val BREADCRUMB = "breadcrumb"
    const val STORAGE = "storage"

    private val search = Def("search", "Search", R.drawable.mix_ic_search)
    private val add = Def("add", "Add", R.drawable.mix_ic_add)
    private val refresh = Def("refresh", "Refresh", R.drawable.mix_ic_refresh)
    private val selectAll = Def("select_all", "Select all", R.drawable.mix_ic_select_all)
    private val servers = Def("servers", "Servers", R.drawable.mix_ic_wifi_tethering)
    private val filter = Def("filter", "Filter", R.drawable.mix_ic_filter_alt)
    private val duplicates = Def("duplicates", "Duplicates", R.drawable.mix_ic_content_copy)

    val menus: List<Menu> = listOf(
        Menu(
            MAIN, "Main menu",
            listOf(
                Def("undo", "Undo", R.drawable.mix_ic_undo), Def("lock", "Lock", R.drawable.mix_ic_lock), Def("tools", "Tools", R.drawable.mix_ic_build),
                filter, search, Def("view", "View", R.drawable.mix_ic_view_list), add, selectAll, Def("sort", "Sort", R.drawable.mix_ic_sort_by_alpha), servers,
                Def("execute", "Execute", R.drawable.mix_ic_terminal), Def("log", "Send log", R.drawable.mix_ic_bug_report),
                Def("hidden", "Show hidden globally", R.drawable.mix_ic_visibility), Def("terminal", "Open in terminal", R.drawable.mix_ic_terminal),
                Def("dual", "Two panels", R.drawable.mix_ic_vertical_split), Def("window", "New window", R.drawable.mix_ic_open_in_new, false),
                Def("settings", "Settings", R.drawable.mix_ic_settings, fixed = true), Def("exit", "Exit", R.drawable.mix_ic_close, fixed = true),
            ),
        ),
        Menu(
            NAVBAR, "Navbar menu",
            listOf(
                Def("full_path", "Show full path"), Def("copy_path", "Copy path"), Def("copy_name", "Copy name"), Def("enter_path", "Enter the path"),
                Def("media_scan", "Refresh Android media-store"), Def("clear_thumbs", "Clear thumbnails cache"), Def("add_to", "Add to"),
                Def("delete", "Delete"), Def("properties", "Properties"), Def("new_tab", "Open in new tab"),
            ),
        ),
        Menu(
            TAB, "Tab menu",
            listOf(
                Def("add_tab", "Add new tab"), Def("default_tab", "Set as default"), Def("reset_tabs", "Reset tabs"), Def("close_tab", "Close tab"),
                Def("close_others", "Close others"), Def("close_left", "Close left tabs"), Def("close_right", "Close right tabs"),
                Def("move_left", "Move to left"), Def("move_right", "Move to right"), Def("clone_tab", "Clone tab"), Def("jump_to", "Jump to"),
                Def("set_home", "Set as home"), Def("save_tabs", "Save tabs…"), Def("properties", "Properties"),
            ),
        ),
        Menu(
            TOOL, "Tool bar",
            listOf(
                search, Def("view", "View", R.drawable.mix_ic_view_list), add, refresh, Def("sort", "Sort", R.drawable.mix_ic_sort_by_alpha), selectAll, servers,
                Def("home", "Home", R.drawable.mix_ic_home, false), Def("up", "Up one folder", R.drawable.mix_ic_arrow_upward, false),
                Def("hidden", "Show hidden", R.drawable.mix_ic_visibility, false), Def("undo", "Undo", R.drawable.mix_ic_undo, false),
                Def("filter", "Filter", R.drawable.mix_ic_filter_alt, false), Def("add_tab", "Add new tab", R.drawable.mix_ic_tab_new, false),
                Def("bookmark", "Add to bookmarks", R.drawable.mix_ic_favorite, false), Def("bin", "Recycle bin", R.drawable.mix_ic_delete, false),
                Def("dual", "Two panels", R.drawable.mix_ic_vertical_split, false),
            ),
        ),
        Menu(
            ACTION, "Action bar",
            listOf(
                Def("delete", "Delete", R.drawable.mix_ic_delete), Def("copy", "Copy", R.drawable.mix_ic_content_copy), Def("move", "Move", R.drawable.mix_ic_content_cut),
                Def("rename", "Rename", R.drawable.mix_ic_text_format), Def("properties", "Properties", R.drawable.mix_ic_info), Def("share", "Share", R.drawable.mix_ic_share),
                Def("archive", "Archive", R.drawable.mix_ic_inventory_2, false), Def("open_with", "Open with", R.drawable.mix_ic_open_in_new, false),
                Def("select_all", "Select all", R.drawable.mix_ic_select_all, false), Def("copy_path", "Copy path", R.drawable.mix_ic_content_paste, false),
                Def("add_to", "Add to", R.drawable.mix_ic_favorite, false),
            ),
        ),
        Menu(
            ACTION_MENU, "Action menu",
            listOf(
                Def("send_to", "Send to…"), Def("open", "Open"), Def("open_with", "Open with…"), Def("archive", "Archive…"), Def("extract", "Extract…"), Def("convert", "Convert…"),
                Def("install", "Install"), Def("uninstall", "Uninstall"), Def("restore", "Restore"), Def("add_to", "Add to…"), Def("pin", "Pin to top"), Def("hide", "Hide"),
                Def("set_as", "Set as…"), Def("new_tab", "Open in new tab"), Def("checksum", "Checksum"), Def("metadata", "Metadata"), Def("edit", "Edit"),
                Def("location", "Go to location"), Def("execute", "Execute"), Def("copy_to", "Copy to…"), Def("move_to", "Move to…"),
                Def("share_link", "Share local link"), Def("move_up", "Move contents up"), Def("terminal", "Open in terminal"), Def("copy_path", "Copy path"), Def("copy_name", "Copy name"),
            ),
        ),
        Menu(
            ADD, "Add",
            listOf(
                Def("folder", "Folder"), Def("file", "File"), Def("database", "Database"), Def("symlink", "Shortcut"), Def("dot_file", "Dot file"),
                Def("document", "Document"), Def("storage", "Storage"),
            ),
        ),
        Menu(
            DOT, "Dot file",
            listOf(".nomedia", ".nosearch", ".nothumbnail", ".nopreview").map { Def(it, it) },
        ),
        Menu(SORT, "Sort", MixOrder.entries.map { Def(it.name, it.title, it.icon) } + Def("options", "Options…")),
        Menu(VIEW, "View", MixMode.entries.map { Def(it.name, it.title, it.icon) } + Def("options", "Options…")),
        Menu(
            SELECT, "Select",
            listOf(
                Def("between", "Between"), Def("alternate", "Alternate"), Def("inverse", "Inverse"), Def("previous", "Previous"), Def("next", "Next"),
                Def("only_files", "Only files"), Def("same_ext", "Same extension"), Def("same_type", "Same type"), Def("none", "None"), Def("all", "All"),
            ),
        ),
        Menu(SERVERS, "Servers", listOf(Def("ftp", "FTP Server"), Def("http", "HTTP/WebDav Server"))),
        Menu(
            BOOKMARKS, "Bookmarks",
            listOf(
                Def("add_storage", "Add storage", fixed = true), Def("add_current", "Add this folder"), Def("create_section", "Create section"),
                Def("reset", "Reset defaults"), Def("remove_all", "Remove All"), Def("export", "Export"), Def("options", "Options…"),
            ),
        ),
        Menu(
            BREADCRUMB, "Breadcrumb",
            listOf(search, add, Def("view", "View"), Def("sort", "Sort"), servers, selectAll, filter, duplicates),
        ),
    )

    fun menu(key: String): Menu = menus.first { it.key == key }

    private var cache: JSONObject? = null
    private fun saved(): JSONObject = cache ?: runCatching { JSONObject(MixPrefs.str("buttons", "{}")) }.getOrElse { JSONObject() }.also { cache = it }

    fun reload() {
        cache = null
    }

    /** All entries in the user's order, with on / off. New entries of a later version are added at their usual place. */
    fun all(key: String): List<Pair<Def, Boolean>> {
        val defs = menu(key).items
        val a = saved().optJSONArray(key) ?: return defs.map { it to it.on }
        val out = ArrayList<Pair<Def, Boolean>>()
        for (i in 0 until a.length()) {
            val o = a.optJSONArray(i) ?: continue
            val d = defs.find { it.id == o.optString(0) } ?: continue
            out.add(d to (o.optBoolean(1) || d.fixed))
        }
        defs.forEachIndexed { i, d -> if (out.none { it.first.id == d.id }) out.add(i.coerceAtMost(out.size), d to d.on) }
        return out
    }

    fun active(key: String): List<Def> = all(key).filter { it.second }.map { it.first }

    fun save(key: String, list: List<Pair<Def, Boolean>>) {
        saved().put(key, JSONArray(list.map { JSONArray().put(it.first.id).put(it.second) }))
        MixPrefs.putStr("buttons", saved().toString())
    }

    fun reset() {
        MixPrefs.putStr("buttons", null)
        cache = null
    }

    /** The window with every bar and menu. */
    fun showEditor(context: Context, onChange: () -> Unit) {
        MixDialog(context, "Buttons").apply {
            for (m in menus) row(m.title) { edit(context, m, onChange) }
            button("Reset") {
                reset()
                onChange()
            }
            button("OK")
            show()
        }
    }

    /** One bar / menu: drag the two lines to move an entry, tick what should be shown. */
    @Suppress("ClickableViewAccessibility")
    fun edit(context: Context, menu: Menu, onChange: () -> Unit) {
        val list = ArrayList(all(menu.key))
        MixDialog(context, menu.title).apply {
            val rv = RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)

            lateinit var touch: ItemTouchHelper
            rv.adapter = object : RecyclerView.Adapter<H>() {
                override fun getItemCount() = list.size
                override fun onCreateViewHolder(parent: ViewGroup, type: Int) = H(
                    LinearLayout(context).apply {
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        layoutParams = RecyclerView.LayoutParams(MATCH, context.dp(38))
                        background = pressBg()
                    }
                )

                override fun onBindViewHolder(h: H, position: Int) {
                    val (def, on) = list[position]
                    h.row.removeAllViews()
                    h.row.addView(context.iconView(R.drawable.mix_ic_drag_handle, mc(C.ACCENT), 22f, 36f).apply {
                        contentDescription = "Move ${def.title}"
                        setOnTouchListener { _, e ->
                            if (e.actionMasked == MotionEvent.ACTION_DOWN) touch.startDrag(h)
                            false
                        }
                    })
                    h.row.addView(context.mixText(def.title, 13.5f, mc(C.POPUP_TEXT), true), lp(0, WRAP, 1f).apply { marginStart = context.dp(6) })
                    if (!def.fixed) {
                        h.row.addView(context.iconView(if (on) R.drawable.mix_ic_check_box else R.drawable.mix_ic_check_box_outline_blank, mc(C.ACCENT), 21f, 30f))
                    }
                    h.row.setOnClickListener {
                        val p = h.bindingAdapterPosition
                        if (def.fixed || p < 0) return@setOnClickListener
                        list[p] = def to !list[p].second
                        notifyItemChanged(p)
                    }
                }
            }
            rv.itemAnimator = null
            touch = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
                override fun onMove(r: RecyclerView, a: RecyclerView.ViewHolder, b: RecyclerView.ViewHolder): Boolean {
                    val from = a.bindingAdapterPosition
                    val to = b.bindingAdapterPosition
                    list.add(to, list.removeAt(from))
                    r.adapter!!.notifyItemMoved(from, to)
                    return true
                }

                override fun onSwiped(h: RecyclerView.ViewHolder, d: Int) = Unit
                override fun isLongPressDragEnabled() = false
            })
            touch.attachToRecyclerView(rv)
            val max = (context.resources.displayMetrics.heightPixels * .62f).toInt()
            scroll.visibility = View.GONE
            (scroll.parent as LinearLayout).addView(rv, 1, lp(MATCH, (list.size * context.dp(38)).coerceAtMost(max)))
            button("Cancel")
            button("Save") {
                save(menu.key, list)
                onChange()
            }
            show()
        }
    }
}
