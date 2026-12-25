package me.zhanghai.android.files.mix69

import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.Paths
import java.io.File
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.file.isMedia
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filelist.isArchiveFile
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.mod69.Mod69DualActivity
import me.zhanghai.android.files.mod69.Mod69Lock
import me.zhanghai.android.files.mod69.Mod69Look
import me.zhanghai.android.files.mod69.Mod69Undo
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** Every menu of the file screen. */
object MixMenus {
    /** The same entries as a pop-up next to a button, or as a window when there is no button. */
    private fun show(s: MixFragment, v: View?, title: String, items: List<MixItem>, header: View? = null, end: Boolean? = null) {
        if (v != null) {
            MixPopup.show(v, items, header, end)
            return
        }
        window(s, title, items)
    }

    fun window(s: MixFragment, title: String, items: List<MixItem>, button: Pair<String, () -> Unit>? = null) {
        MixDialog(s.ctx, title).apply {
            for (i in items) {
                if (i.center) {
                    add(s.ctx.mixText(i.title, 13.5f, mc(C.POPUP_TEXT), true).apply {
                        gravity = android.view.Gravity.CENTER
                        background = pressBg()
                        setOnClickListener { dismiss(); i.onClick() }
                    }, s.ctx.dp(40))
                } else {
                    val icon = when {
                        i.checked != null -> if (i.checked) R.drawable.mix_ic_check_box else R.drawable.mix_ic_check_box_outline_blank
                        i.radio != null -> if (i.radio) R.drawable.mix_ic_radio_button_checked else R.drawable.mix_ic_radio_button_unchecked
                        else -> i.icon
                    }
                    row(i.title, i.subtitle, icon) { dismiss(); i.onClick() }
                }
            }
            button?.let { (t, f) -> button(t) { f() } }
            show()
        }
    }

    // ------------------------------------------------------------------ tool bar and main menu

    fun runTool(s: MixFragment, id: String, v: View?) {
        val dir = MixPlace.path(s.tab.place)
        when (id) {
            "search" -> s.bars.openSearch()
            "view" -> view(s, v)
            "add" -> add(s, v)
            "refresh" -> {
                s.pane?.reload()
                s.say("Refresh")
            }
            "sort" -> sort(s, v)
            "select_all" -> selectAll(s)
            "servers" -> servers(s, v)
            "home" -> s.home()
            "up" -> s.up()
            "hidden" -> s.toggleHidden()
            "undo" -> Mod69Undo.show(s.ctx) { s.pane?.reload() }
            "filter" -> filter(s)
            "add_tab" -> s.addTab()
            "bookmark" -> dir?.let { MixOps.bookmark(s.ctx, it) }
            "bin" -> s.go(MixOps.binPath)
            "dual" -> two(s)
            "duplicates" -> duplicates(s)
            "tools" -> tools(s)
            "lock" -> lock(s)
            "execute" -> MixShell.window(s.ctx, s.pane?.linuxDir)
            "log" -> MixLog.show(s.ctx)
            "terminal" -> s.pane?.linuxDir?.let { MixOps.terminal(s.ctx, it) } ?: s.say("This works in folders on the phone")
            "window" -> s.ctx.startActivity(
                Intent(s.ctx, me.zhanghai.android.files.filelist.FileListActivity::class.java).setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
            )
            "settings" -> s.ctx.startActivity(Intent(s.ctx, MixSettingsActivity::class.java))
            "exit" -> s.requireActivity().finishAndRemoveTask()
        }
    }

    fun main(s: MixFragment, v: View) {
        val items = ArrayList<MixItem>()
        for (d in MixButtons.active(MixButtons.MAIN)) {
            when (d.id) {
                "undo" -> if (MixPrefs.undo) items += MixItem(d.title) { runTool(s, d.id, v) }
                "hidden" -> items += MixItem(d.title, checked = s.showHidden) { s.toggleHidden() }
                // these open as windows from here, like the ones in the tool bar open as menus
                "view", "sort", "add", "servers" -> items += MixItem(d.title) { runTool(s, d.id, null) }
                "exit", "settings" -> items += MixItem(d.title) { runTool(s, d.id, v) }
                else -> items += MixItem(d.title) { runTool(s, d.id, v) }
            }
        }
        MixPopup.show(v, items, alignEnd = true)
    }

    /** The three dots at the end of the path line. */
    fun path(s: MixFragment, v: View) = MixPopup.show(v, MixButtons.active(MixButtons.BREADCRUMB).map { d -> MixItem(d.title) { runTool(s, d.id, null) } }, alignEnd = true)

    private fun two(s: MixFragment) {
        val here = s.pane?.linuxDir
        val other = s.tabs.list.firstOrNull { it !== s.tab && MixPlace.path(it.place)?.isLinuxPath == true }?.place
        s.ctx.startActivity(Mod69DualActivity.intent(s.ctx).apply { if (here != null) putExtra(Mod69DualActivity.EXTRA_PATHS, arrayOf(here, other ?: here)) })
    }

    private fun lock(s: MixFragment) {
        Mod69Lock.lockNow(s.requireActivity())
    }

    fun tools(s: MixFragment) = window(
        s, "Tools",
        listOf(
            MixItem("Duplicates") { duplicates(s) },
            MixItem("…/Android/data/") {
                s.ctx.startActivity(Intent(s.ctx, me.zhanghai.android.files.storage.AddStorageDialogActivity::class.java))
            },
            MixItem("Recycle bin") { s.go(MixOps.binPath) },
            MixItem("Empty the recycle bin") {
                s.ctx.ask("Empty the recycle bin", "Everything in the bin will be deleted for good.", "Empty") { Mod69Bin.emptyBin(s.ctx) }
            },
        ),
    )

    private fun duplicates(s: MixFragment) {
        val dir = s.pane?.linuxDir
        if (dir == null) s.say("Open a folder on the phone first") else MixDuplicates.find(s, File(dir))
    }

    fun filter(s: MixFragment) {
        val ids = listOf(MixCategory.DOCUMENT, MixCategory.IMAGE, MixCategory.AUDIO, MixCategory.VIDEO, MixCategory.ARCHIVE, MixCategory.APK)
        fun set(k: String?) {
            s.tab.kind = k
            s.pane?.apply(false)
            s.render(false)
            s.say(if (k == null) "Filter is off" else "Only ${MixCategory.title(k)} files and folders")
        }
        window(s, "Filter", ids.map { id -> MixItem(MixCategory.title(id), MixCategory.icon(id)) { set(id) } }, "Reset" to { set(null) })
    }

    // ------------------------------------------------------------------ view and sort

    fun view(s: MixFragment, v: View?) {
        val now = MixStore.mode(s.tab.place)
        val items = MixButtons.active(MixButtons.VIEW).map { d ->
            if (d.id == "options") MixItem("Options…", center = true) { viewOptions(s) } else {
                val m = MixMode.valueOf(d.id)
                MixItem(m.title, m.icon) {
                    if (m != now) {
                        if (MixPrefs.resetGrid) MixPrefs.resetSizes(m)
                        MixStore.setMode(s.tab.place, m)
                        if (MixPrefs.viewGlobal) s.relookAll() else s.pane?.relook()
                        s.render()
                    }
                }
            }
        }
        show(s, v, "View", items)
    }

    fun viewOptions(s: MixFragment) {
        MixDialog(s.ctx, "Options", wide = true).apply {
            row("Thumbnail Quality…") { quality(s) }
            check("Show hidden globally", s.showHidden) { s.toggleHidden() }
            check("Swipe down to refresh", MixPrefs.pullRefresh) { MixPrefs.pullRefresh = it }
            check("Swipe down to show/hide hidden files", MixPrefs.pullHidden) { MixPrefs.pullHidden = it }
            check("Load thumbnails while scrolling", MixPrefs.thumbsWhileScrolling) { MixPrefs.thumbsWhileScrolling = it }
            check("Change view mode globally", MixPrefs.viewGlobal) {
                MixPrefs.viewGlobal = it
                if (it) MixStore.setMode(s.tab.place, MixStore.mode(s.tab.place))
            }
            check("Crop thumbnails", MixPrefs.cropThumbs) { MixPrefs.cropThumbs = it }
            check("Show thumbnails", MixPrefs.showThumbs) { MixPrefs.showThumbs = it }
            check("Show extensions", MixPrefs.showExtensions) { MixPrefs.showExtensions = it }
            check("Show full long names", MixPrefs.fullNames) { MixPrefs.fullNames = it }
            check("Auto folder preview", MixPrefs.folderPreview) { MixPrefs.folderPreview = it }
            check("Folder media symbols", MixPrefs.mediaSymbols) { MixPrefs.mediaSymbols = it }
            check("Highlight visited folders", MixPrefs.highlightVisited) { MixPrefs.highlightVisited = it }
            check("Pinch to zoom", MixPrefs.pinch, "Two fingers sideways: size of the pictures. Up / down: size of the names") { MixPrefs.pinch = it }
            check("Reset grid size on view change", MixPrefs.resetGrid) { MixPrefs.resetGrid = it }
            check("Drag and Drop", MixPrefs.dragDrop) { MixPrefs.dragDrop = it }
            check("Show-hide bars by scrolling", MixPrefs.hideBars) { MixPrefs.hideBars = it }
            check("Full dual panel", MixPrefs.dualFull, "Two folders next to each other, also when the phone is upright") { MixPrefs.dualFull = it }
            check("Dual panel in landscape", MixPrefs.dualLandscape) { MixPrefs.dualLandscape = it }
            check("More details", MixPrefs.moreDetails) { MixPrefs.moreDetails = it }
            dialog.setOnDismissListener {
                if (s.view != null) s.optionsChanged()
            }
            show()
        }
    }

    private fun quality(s: MixFragment) {
        val sizes = listOf(128 to "Low (fast)", 192 to "Medium", 256 to "High", 384 to "Highest")
        window(s, "Thumbnail Quality", sizes.map { (px, t) -> MixItem(t, radio = MixPrefs.thumbQuality == px) { MixPrefs.thumbQuality = px } })
    }

    fun sort(s: MixFragment, v: View?) {
        val items = MixButtons.active(MixButtons.SORT).map { d ->
            if (d.id == "options") MixItem("Options…", center = true) { sortOptions(s) } else {
                val o = MixOrder.valueOf(d.id)
                MixItem(o.title, o.icon) {
                    if (o == MixOrder.SHUFFLED) MixStore.shuffle()
                    MixStore.setOrder(s.tab.place, o)
                    s.pane?.relook()
                    s.render()
                }
            }
        }
        show(s, v, "Sort", items)
    }

    private fun sortOptions(s: MixFragment) {
        MixDialog(s.ctx, "Options").apply {
            lateinit var files: MixCheckRow
            val folders = check("Folders first", MixPrefs.foldersFirst) {
                MixPrefs.foldersFirst = it
                if (it) {
                    MixPrefs.filesFirst = false
                    files.checked = false
                }
            }
            files = check("Files first", MixPrefs.filesFirst) {
                MixPrefs.filesFirst = it
                if (it) {
                    MixPrefs.foldersFirst = false
                    folders.checked = false
                }
            }
            check("Dot files first", MixPrefs.dotFirst) { MixPrefs.dotFirst = it }
            check("Recursive", MixPrefs.sortRecursive, "Folders inside use the same order") { MixPrefs.sortRecursive = it }
            check("Alphanumeric", MixPrefs.alphanumeric, "2 comes before 10") { MixPrefs.alphanumeric = it }
            check("Sections", MixPrefs.sections) { MixPrefs.sections = it }
            dialog.setOnDismissListener { if (s.view != null) s.relookAll() }
            show()
        }
    }

    // ------------------------------------------------------------------ add

    fun add(s: MixFragment, v: View?) {
        val dir = MixPlace.path(s.tab.place)?.takeIf { MixPlace.isFolder(s.tab.place) }
        val can = dir != null && s.pane?.isWritable == true
        val items = MixButtons.active(MixButtons.ADD).map { d ->
            MixItem(d.title, enabled = can || d.id == "storage" || d.id == "document") {
                val done: (Path) -> Unit = { p ->
                    if (dir?.isLinuxPath != true) s.pane?.reload()
                    s.pane?.reveal(p)
                }
                when (d.id) {
                    "folder" -> MixWindows.addFolder(s.ctx, dir!!, { s.taken(it) }, done)
                    "file" -> MixWindows.addFile(s.ctx, dir!!, { s.taken(it) }, done)
                    "database" -> MixWindows.addDatabase(s.ctx, dir!!, done)
                    "symlink" -> MixWindows.addLink(s.ctx, dir!!, { cb -> MixPicker.show(s.ctx, "Path", dir) { cb(it) } }, done)
                    "dot_file" -> dotFile(s, dir!!)
                    "document" -> s.ctx.startActivity(Intent(s.ctx, me.zhanghai.android.files.storage.AddDocumentTreeActivity::class.java).also { putTree(it) })
                    "storage" -> MixStorages.addWindow(s.ctx)
                }
            }
        }
        show(s, v, "Add", items)
    }

    private fun putTree(i: Intent) = MixStorages.treeArgs(i)

    private fun dotFile(s: MixFragment, dir: Path) {
        val what = mapOf(
            ".nomedia" to "Pictures and music in here stay out of the gallery",
            ".nosearch" to "Searches skip this folder",
            ".nothumbnail" to "No small pictures in here",
            ".nopreview" to "This folder's icon shows no picture",
        )
        window(s, "Dot file", MixButtons.active(MixButtons.DOT).map { d ->
            MixItem(d.title, subtitle = what[d.id]) {
                MixStat.load({ dir.resolve(d.id).also { if (!Files.exists(it)) Files.createFile(it) } }) { p ->
                    if (p == null) s.say("It could not be made here") else {
                        MixFolder.forget()
                        s.say("${d.id} is there now")
                        s.pane?.reveal(p)
                    }
                }
            }
        })
    }

    // ------------------------------------------------------------------ servers

    fun servers(s: MixFragment, v: View?) = show(s, v, "Servers", MixServers.items(s.ctx))

    // ------------------------------------------------------------------ select

    private fun selectAll(s: MixFragment) {
        val p = s.pane ?: return
        val all = p.shown.filter { s.canMark(it) }
        if (s.tab.marks.size == all.size) p.clearMarks() else p.mark(all)
    }

    fun select(s: MixFragment, v: View) {
        val p = s.pane ?: return
        val all = p.shown
        val marks = s.tab.marks
        fun at() = all.indices.filter { all[it].path in marks }
        fun same(k: (FileItem) -> String) {
            val wanted = marks.values.map(k).toSet()
            p.mark(all.filter { k(it) in wanted })
        }
        fun ext(f: FileItem) = if (f.attributes.isDirectory) "/" else f.name.substringAfterLast('.', "").lowercase()
        val items = MixButtons.active(MixButtons.SELECT).map { d ->
            MixItem(d.title) {
                when (d.id) {
                    "between" -> at().let { i -> if (i.isNotEmpty()) p.mark(all.subList(i.first(), i.last() + 1)) }
                    "alternate" -> at().let { i -> if (i.isNotEmpty()) p.mark((i.first() until all.size step 2).map { all[it] }) }
                    "inverse" -> p.mark(all.filter { it.path !in marks })
                    "previous" -> at().firstOrNull()?.let { i -> p.mark(all.subList(0, i + 1)) }
                    "next" -> at().firstOrNull()?.let { i -> p.mark(all.subList(i, all.size)) }
                    "only_files" -> p.mark(all.filter { !it.attributes.isDirectory })
                    "same_ext" -> same(::ext)
                    "same_type" -> same { f -> if (f.attributes.isDirectory) "/" else f.mimeType.value.substringBefore('/') }
                    "none" -> p.clearMarks()
                    "all" -> p.mark(all)
                }
            }
        }
        MixPopup.show(v, items, alignEnd = false)
    }

    // ------------------------------------------------------------------ title and path

    /** Storage details, then the folders above this one. */
    fun title(s: MixFragment, v: View) {
        val c = s.ctx
        val path = MixPlace.path(s.tab.place)
        val items = ArrayList<MixItem>()
        var header: View? = null
        if (path == null) {
            items += MixItem("Home", R.drawable.mix_ic_home) { s.go(MixPlace.HOME) }
            for (st in MixStorages.all(c)) items += MixItem(st.name, st.icon) { s.go(st.place) }
        } else {
            val root = MixStorage.rootOf(path)
            val lines = ArrayList<String>()
            root?.first?.let { r ->
                MixStorage.space(r)?.let {
                    lines += "Total: ${MixFormat.size(it.total)}"
                    lines += "Free: ${MixFormat.size(it.free)}"
                }
                if (r.isLinuxPath) MixMounts.of(r.toString())?.let { m ->
                    lines += "Mount point: ${m.point}"
                    lines += "Device: ${m.device}"
                    lines += "Type: ${m.type}"
                }
            }
            header = LinearLayout(c).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(17), dp(8), dp(20), dp(6))
                background = pressBg()
                addView(c.iconView(R.drawable.mix_ic_storage, mc(C.ACCENT), 20f))
                addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(c.mixText(root?.second ?: path.fileSystem.toString(), 13.5f, mc(C.POPUP_TEXT), true))
                    if (lines.isNotEmpty()) addView(c.mixText(lines.joinToString("\n"), 11f, mc(C.DIM), false, 0).apply { ellipsize = null })
                }, lp(WRAP, WRAP).apply { marginStart = dp(12) })
                setOnClickListener {
                    MixPopup.close()
                    root?.let { r -> s.go(r.first) }
                }
            }
            for (p in MixStorage.trail(path).drop(1)) {
                items += MixItem(MixPlace.title(MixPlace.of(p)), if (p == path) R.drawable.mix_ic_folder_open else R.drawable.mix_ic_folder) { s.go(p) }
            }
        }
        MixPopup.show(v, items, header, false)
    }

    /** Hold a folder in the path line. */
    fun crumb(s: MixFragment, v: View, place: String) {
        val path = MixPlace.path(place) ?: return
        val c = s.ctx
        val items = MixButtons.active(MixButtons.NAVBAR).mapNotNull { d ->
            val run: (() -> Unit)? = when (d.id) {
                "full_path" -> ({ MixDialog(c, "Path").apply { text(path.toUserFriendlyString()).setTextIsSelectable(true); button("Copy") { MixWindows.copyText(c, path.toUserFriendlyString()) }; show() } })
                "copy_path" -> ({ MixWindows.copyText(c, path.toUserFriendlyString()) })
                "copy_name" -> ({ MixWindows.copyText(c, path.name) })
                "enter_path" -> ({ enterPath(s, path) })
                "media_scan" -> if (!path.isLinuxPath) null else ({ scan(s, path.toString()) })
                "clear_thumbs" -> ({ clearThumbs(s) })
                "add_to" -> ({ MixOps.addTo(s, listOf(path to MimeType.DIRECTORY), v) })
                "delete" -> if (MixStorage.rootName(path) != null) null else ({ deleteFolder(s, path) })
                "properties" -> ({ MixProps.show(s, path) })
                "new_tab" -> ({ s.addTab(place) })
                else -> null
            }
            run?.let { MixItem(d.title) { it() } }
        }
        MixPopup.show(v, items)
    }

    fun enterPath(s: MixFragment, now: Path?) = s.ctx.askText("Enter the path", "Path", now?.toUserFriendlyString() ?: "/storage/emulated/0/", "Go") { t ->
        val text = t.trim()
        val p = if (text.startsWith("/")) Paths.get(text) else MixPlace.path(text)
        MixStat.load({ p!!.loadFileItem() }) { f ->
            when {
                f == null -> s.say("There is nothing at this path")
                f.attributes.isDirectory -> s.go(f.path)
                else -> {
                    f.path.parent?.let { s.go(it) }
                    s.pane?.reveal(f.path)
                }
            }
        }
    }

    private fun deleteFolder(s: MixFragment, path: Path) = MixStat.load({ path.loadFileItem() }) { f ->
        if (f != null) MixWindows.delete(s.ctx, listOf(f)) { if (MixPlace.path(s.tab.place)?.startsWith(path) == true) s.up() }
    }

    private fun scan(s: MixFragment, dir: String) {
        s.say("Telling the phone about the files…")
        MixStat.load({
            val out = ArrayList<String>()
            File(dir).walkTopDown().maxDepth(8).filter { it.isFile }.take(5000).forEach { out.add(it.path) }
            android.media.MediaScannerConnection.scanFile(s.ctx.applicationContext, out.toTypedArray(), null, null)
            out.size
        }) { n -> s.say(if (n == null) "It didn't work" else "$n files refreshed") }
    }

    private fun clearThumbs(s: MixFragment) {
        val loader = coil.Coil.imageLoader(s.ctx)
        loader.memoryCache?.clear()
        @OptIn(coil.annotation.ExperimentalCoilApi::class)
        MixStat.background { loader.diskCache?.clear() }
        MixThumbs.clear()
        MixFolder.clear()
        s.relookAll()
        s.say("Thumbnails are made again")
    }

    // ------------------------------------------------------------------ tabs

    fun tabs(s: MixFragment, v: View) {
        val t = s.tabs
        val items = ArrayList<MixItem>()
        items += MixItem("Add new tab") { s.addTab() }
        items += MixItem("Reset tabs") {
            t.reset()
            s.tabsChanged()
        }
        items += MixItem("Save tabs…") {
            s.ctx.ask("Save tabs", "These ${t.list.size} tabs open again with \"Reset tabs\".", "Save") {
                t.saveAsDefault()
                s.say("Saved")
            }
        }
        if (t.list.size > 1) items += MixItem("Jump to…") { jump(s) }
        MixPopup.show(v, items)
    }

    private fun jump(s: MixFragment) = window(s, "Jump to", s.tabs.list.mapIndexed { i, x ->
        MixItem(MixPlace.title(x.place), if (MixPlace.isHome(x.place)) R.drawable.mix_ic_home else R.drawable.mix_ic_folder, subtitle = MixPlace.path(x.place)?.toUserFriendlyString()) { s.switchTo(i) }
    })

    fun tab(s: MixFragment, v: View, i: Int) {
        val t = s.tabs
        val x = t.list.getOrNull(i) ?: return
        val many = t.list.size > 1
        val items = MixButtons.active(MixButtons.TAB).mapNotNull { d ->
            val run: (() -> Unit)? = when (d.id) {
                "default_tab" -> ({ t.setDefault(x.place); s.say("The app starts with this tab after \"Reset tabs\"") })
                "clone_tab" -> ({ s.addTab(x.place) })
                "set_home" -> ({ MixTabList.home = x.place; s.say("The house button opens ${MixPlace.title(x.place)}") })
                "properties" -> MixPlace.path(x.place)?.let { p -> { MixProps.show(s, p) } }
                "close_tab" -> if (many) ({ s.closeTab(i) }) else null
                "close_others" -> if (many) ({ t.keepOnly(listOf(x)); s.tabsChanged() }) else null
                "close_left" -> if (i > 0) ({ t.keepOnly(t.list.drop(i)); s.tabsChanged() }) else null
                "close_right" -> if (i < t.list.size - 1) ({ t.keepOnly(t.list.take(i + 1)); s.tabsChanged() }) else null
                "move_left" -> if (i > 0) ({ t.move(i, i - 1); s.tabsChanged() }) else null
                "move_right" -> if (i < t.list.size - 1) ({ t.move(i, i + 1); s.tabsChanged() }) else null
                "jump_to" -> if (many) ({ jump(s) }) else null
                else -> null
            }
            run?.let { MixItem(d.title) { it() } }
        }
        MixPopup.show(v, items)
    }

    // ------------------------------------------------------------------ marked files

    fun runAction(s: MixFragment, id: String, v: View) {
        val files = s.tab.marks.values.toList()
        val one = files.singleOrNull()
        val c = s.ctx
        when (id) {
            "delete" -> MixOps.delete(s)
            "copy" -> MixOps.copy(s, false)
            "move" -> MixOps.copy(s, true)
            "rename" -> MixOps.rename(s)
            "properties" -> if (one != null) MixProps.show(s, one.path) else MixProps.many(s, files)
            "share", "send_to" -> MixOps.share(s)
            "select_all" -> selectAll(s)
            "open" -> one?.let { s.pane?.clearMarks(); s.open(it) }
            "open_with" -> one?.let { MixOps.openWith(s, it); s.pane?.clearMarks() }
            "archive" -> MixOps.archive(s)
            "extract" -> MixOps.extract(s)
            "install" -> one?.let { MixOps.install(s, it); s.pane?.clearMarks() }
            "uninstall" -> one?.let { f -> MixApk.packageOf(c, f.path.toString())?.let { MixOps.uninstall(c, it) }; s.pane?.clearMarks() }
            "restore" -> MixOps.restore(s)
            "add_to" -> MixOps.addTo(s, files.map { it.path to if (it.attributes.isDirectory) MimeType.DIRECTORY else it.mimeType }, v)
            "pin" -> {
                files.forEach { MixPins.toggle(it.path.toString()) }
                s.pane?.clearMarks()
                s.pane?.relook()
            }
            "hide" -> MixOps.hide(s)
            "set_as" -> one?.let { MixOps.setAs(s, it) }
            "new_tab" -> {
                val dirs = files.filter { it.attributes.isDirectory }
                s.pane?.clearMarks()
                dirs.forEach { s.addTab(MixPlace.of(it.path), dirs.size == 1) }
            }
            "checksum" -> one?.let { MixProps.checksum(c, it.path) }
            "metadata" -> one?.let { MixProps.metadata(c, it) }
            "edit" -> one?.let { MixOps.edit(s, it) }
            "location" -> one?.let { f ->
                f.path.parent?.let { s.go(it) }
                s.pane?.reveal(f.path)
            }
            "execute" -> one?.let { MixShell.window(c, it.path.parent?.toString(), "sh \"${it.name}\"") }
            "copy_to" -> MixOps.copyTo(s, false)
            "move_to" -> MixOps.copyTo(s, true)
            "move_up" -> MixOps.moveUp(s)
            "terminal" -> one?.let { MixOps.terminal(c, it.path.toString()) }
            "copy_path" -> {
                MixWindows.copyText(c, MixOps.paths(files.map { it.path }))
                s.pane?.clearMarks()
            }
            "copy_name" -> {
                MixWindows.copyText(c, files.joinToString("\n") { it.name })
                s.pane?.clearMarks()
            }
            "convert" -> MixConvert.show(s, files)
            "share_link" -> MixServers.shareLink(s, files)
        }
    }

    fun actions(s: MixFragment, v: View) {
        val files = s.tab.marks.values.toList()
        if (files.isEmpty()) return
        val one = files.singleOrNull()
        val dirs = files.count { it.attributes.isDirectory }
        val local = files.all { it.path.isLinuxPath }
        val inArchive = files.any { it.path.isArchivePath }
        val readOnly = files.any { it.path.fileSystem.isReadOnly }
        val apk = one != null && one.mimeType.isApk
        val inBin = local && files.all { Mod69Bin.isInBin(it.path) }
        val elsewhere = s.tab.query != null || !MixPlace.isFolder(s.tab.place)
        fun fits(id: String): Boolean = when (id) {
            "send_to" -> !inArchive
            "open", "open_with" -> one != null && (id == "open" || dirs == 0) && !(inArchive && id == "open_with")
            "archive" -> true
            "extract" -> files.all { it.isArchiveFile } || inArchive
            "install" -> apk
            "uninstall" -> apk && MixApk.installed(s.ctx, one!!.path.toString())
            "restore" -> inBin
            "add_to" -> !inArchive
            "pin" -> !elsewhere
            "hide", "move_to" -> !readOnly
            "set_as" -> one != null && (one.mimeType.isImage || one.mimeType.value.startsWith("audio/"))
            "new_tab" -> dirs > 0
            "checksum" -> one != null && dirs == 0
            "metadata" -> one != null && (one.mimeType.isImage || one.mimeType.isMedia || apk)
            "edit" -> one != null && dirs == 0 && (one.mimeType.isImage || MixViewer.forFile(one) { it }.any { it.id == "text" })
            "location" -> one != null && elsewhere
            "execute" -> one != null && local && one.name.endsWith(".sh")
            "move_up" -> dirs == files.size && !readOnly
            "terminal" -> one != null && dirs == 1 && local
            "convert" -> dirs == 0 && files.all { it.mimeType.isImage } && local
            "share_link" -> local
            else -> true
        }
        val items = MixButtons.active(MixButtons.ACTION_MENU).filter { fits(it.id) }.map { d ->
            val title = when {
                d.id == "hide" && files.all { it.name.startsWith(".") } -> "Unhide"
                d.id == "pin" && files.all { MixPins.has(it.path.toString()) } -> "Unpin"
                d.id == "extract" && inArchive -> "Extract to…"
                else -> d.title
            }
            MixItem(title) { runAction(s, d.id, v) }
        }
        MixPopup.show(v, items, alignEnd = true)
    }

    @Suppress("unused")
    private val keep = listOf(FileJobService::class, Mod69Look::class)
}
