package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.Paths
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.guessFromPath
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filelist.FileListActivity
import me.zhanghai.android.files.filelist.OpenFileActivity
import me.zhanghai.android.files.filelist.isArchiveFile
import me.zhanghai.android.files.filelist.listablePath
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.navigation.BookmarkDirectories
import me.zhanghai.android.files.navigation.BookmarkDirectory
import me.zhanghai.android.files.provider.archive.archiveFile
import me.zhanghai.android.files.provider.archive.createArchiveRootPath
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.viewer.image.ImageViewerActivity
import me.zhanghai.android.libarchive.Archive

/** What the action buttons and menus do with files. */
object MixOps {
    private fun marked(s: MixFragment): List<FileItem> = s.tab.marks.values.toList()
    private fun done(s: MixFragment) = s.pane?.clearMarks()

    // ------------------------------------------------------------------ opening

    /** Swiping in the picture viewer goes through the pictures as they are sorted here. */
    fun extras(s: MixFragment, f: FileItem): (Intent) -> Intent = { i ->
        if (f.mimeType.isImage) {
            var list = s.pane?.shown.orEmpty().filter { it.mimeType.isImage || it.path == f.path }.map { it.path }
            var at = list.indexOf(f.path)
            if (at >= 0) {
                if (list.size > 1000) {
                    val from = (at - 500).coerceIn(0, list.size - 1000)
                    list = list.subList(from, from + 1000)
                    at -= from
                }
                ImageViewerActivity.putExtras(i, list, at)
            }
        }
        i
    }

    /** The app the phone always uses for this file (null = the phone would ask). */
    private fun usual(context: Context, i: Intent): ResolveInfo? {
        val pm = context.packageManager
        val r = @Suppress("DEPRECATION") pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) ?: return null
        val n = r.activityInfo.name.lowercase()
        // "Save as" of this app takes every file type, it is not an app to open things with
        if (r.activityInfo.packageName == context.packageName && n.contains("saveas")) return null
        return r.takeIf { it.activityInfo.packageName != "android" && !n.contains("resolver") && !n.contains("chooser") }
    }

    fun open(s: MixFragment, f: FileItem) {
        val c = s.ctx
        val e = extras(s, f)
        s.tab.cameFrom = f.path
        s.pane?.adapter?.let { a ->
            val old = a.cameFrom
            a.cameFrom = f.path
            old?.let { p -> a.position(p).takeIf { it >= 0 }?.let { a.notifyItemChanged(it) } }
            a.position(f.path).takeIf { it >= 0 }?.let { a.notifyItemChanged(it) }
        }
        if (f.attributes.isDirectory) {
            s.go(f.path)
            return
        }
        if (f.path.isArchivePath) {
            // it has to be unpacked first
            FileJobService.open(f.path, f.mimeType, false, c)
            return
        }
        MixHistory.add(MixPlace.of(f.path))
        MixWindows.remembered(f.name)?.let { to ->
            MixWindows.view(c, f.path, f.mimeType, e, to)
            return
        }
        if (f.mimeType.isApk) {
            openWith(s, f)
            return
        }
        if (f.isArchiveFile && MixPrefs.openArchive) {
            s.go(f.listablePath)
            return
        }
        val inside = MixViewer.forFile(f, e)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(f.path.fileProviderUri, f.mimeType.value).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val usual = usual(c, view)
        when {
            usual != null -> MixWindows.view(c, f.path, f.mimeType, e)
            // pictures and texts open here, the rest asks which app
            inside.firstOrNull()?.id in setOf("image", "text", "font", "db") -> inside.first().open(c, f)
            else -> openWith(s, f)
        }
    }

    fun openWith(s: MixFragment, f: FileItem) {
        val c = s.ctx
        val e = extras(s, f)
        val apk = f.mimeType.isApk && f.path.isLinuxPath
        val inside = ArrayList<MixViewer.Entry>()
        if (apk) inside += MixViewer.Entry("install", "Install", R.drawable.mix_ic_android) { _, x -> install(s, x) }
        if (f.isArchiveFile) inside += MixViewer.Entry("archive", "Look inside", R.drawable.mix_ic_folder_open) { _, x -> s.go(x.listablePath) }
        inside += MixViewer.forFile(f, e)
        MixWindows.openWith(c, f, e, inside, apk = if (apk) { d -> MixApk.header(d, f.path.toString()) } else null)
    }

    fun install(s: MixFragment, f: FileItem) {
        if (f.path.isLinuxPath && Build.VERSION.SDK_INT >= 24) {
            @Suppress("DEPRECATION")
            MixWindows.launch(s.ctx, Intent(Intent.ACTION_INSTALL_PACKAGE, f.path.fileProviderUri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } else {
            FileJobService.installApk(f.path, s.ctx)
        }
    }

    // ------------------------------------------------------------------ copy, move, delete, rename

    fun copy(s: MixFragment, move: Boolean) {
        val files = marked(s)
        if (files.isEmpty()) return
        if (move && files.any { it.path.fileSystem.isReadOnly }) {
            s.say("Files in here can only be copied")
            return
        }
        MixTasks.add(move, files)
        s.say("Added to the task list.")
        done(s)
    }

    /** Copy to… / Move to… */
    fun copyTo(s: MixFragment, move: Boolean) {
        val files = marked(s)
        MixPicker.show(s.ctx, if (move) "Move to…" else "Copy to…", MixPlace.path(s.tab.place)) { to ->
            MixTasks.run(files.map { it.path }, move, to, s.ctx)
            done(s)
        }
    }

    /** [bin] = straight to the recycle bin (Delete button held). */
    fun delete(s: MixFragment, bin: Boolean = false) {
        val files = marked(s)
        if (files.isEmpty()) return
        if (files.any { it.path.fileSystem.isReadOnly }) {
            s.say("Nothing can be deleted in here")
            return
        }
        if (bin && files.all { it.path.isLinuxPath && !Mod69Bin.isInBin(it.path) }) {
            if (Mod69Bin.moveToBin(files.map { it.path }.sortedBy { it.toUri() }, s.ctx)) {
                done(s)
                return
            }
        }
        MixWindows.delete(s.ctx, files) { done(s) }
    }

    fun rename(s: MixFragment) {
        val files = marked(s)
        if (files.isEmpty()) return
        if (files.any { it.path.fileSystem.isReadOnly }) {
            s.say("Nothing can be renamed in here")
            return
        }
        if (files.size == 1) {
            val f = files[0]
            MixWindows.rename(s.ctx, f, { s.taken(it) }) { new ->
                FileJobService.rename(f.path, new, s.ctx)
                MixWindows.undoRename(f.path, new)
                done(s)
                s.pane?.reveal(f.path.resolveSibling(new))
            }
        } else {
            MixWindows.renameMany(s.ctx, files) { list ->
                list.forEach { (p, new) -> FileJobService.rename(p, new, s.ctx) }
                done(s)
            }
        }
    }

    /** Hidden = the name starts with a dot. */
    fun hide(s: MixFragment) {
        val files = marked(s)
        val hide = files.any { !it.name.startsWith(".") }
        for (f in files) {
            val new = if (hide) (if (f.name.startsWith(".")) continue else "." + f.name) else f.name.trimStart('.')
            if (new.isEmpty() || new == f.name) continue
            FileJobService.rename(f.path, new, s.ctx)
            MixWindows.undoRename(f.path, new)
        }
        done(s)
        if (hide && !s.showHidden) s.say("Hidden. Menu > Show hidden globally shows it again")
    }

    /** The content of the marked folders goes one level up. */
    fun moveUp(s: MixFragment) {
        val dirs = marked(s).filter { it.attributes.isDirectory }
        for (d in dirs) {
            val to = d.path.parent ?: continue
            MixStat.load({ children(d.path) }) { c -> if (c.isNullOrEmpty()) s.say("\"${d.name}\" is empty") else MixTasks.run(c, true, to, s.ctx) }
        }
        done(s)
    }

    fun children(dir: Path): List<Path> = Files.newDirectoryStream(dir).use { it.toList() }

    fun drop(s: MixFragment, paths: List<Path>, what: Int, target: Path, onlyFiles: Boolean) {
        val c = s.ctx.applicationContext
        fun run(list: List<Path>) = when (what) {
            0 -> MixTasks.run(list, false, target, c)
            1 -> MixTasks.run(list, true, target, c)
            else -> {
                val name = (if (list.size == 1) list[0].name.substringBeforeLast('.', list[0].name) else target.name) + ".zip"
                FileJobService.archive(list.sortedBy { it.toUri() }, free(target, name), Archive.FORMAT_ZIP, Archive.FILTER_NONE, null, c)
            }
        }
        MixStat.load({
            if (!Files.exists(target)) Files.createDirectories(target)
            if (!onlyFiles) paths else {
                // only the files, also those inside marked folders
                val out = ArrayList<Path>()
                fun walk(p: Path, depth: Int) {
                    if (Files.isDirectory(p)) {
                        if (depth < 30) children(p).forEach { walk(it, depth + 1) }
                    } else out.add(p)
                }
                paths.forEach { walk(it, 0) }
                out
            }
        }) { l -> if (l.isNullOrEmpty()) s.say("Nothing to do") else run(l) }
    }

    /** "name (1).zip" when "name.zip" is taken */
    fun free(dir: Path, name: String): Path {
        var p = dir.resolve(name)
        if (!Files.exists(p)) return p
        val base = name.substringBeforeLast('.', name)
        val ext = name.removePrefix(base)
        for (i in 1..999) {
            p = dir.resolve("$base ($i)$ext")
            if (!Files.exists(p)) return p
        }
        return p
    }

    // ------------------------------------------------------------------ archives

    private class Kind(val title: String, val ext: String, val format: Int, val filter: Int, val password: Boolean = false)

    private val kinds = listOf(
        Kind("ZIP", ".zip", Archive.FORMAT_ZIP, Archive.FILTER_NONE, true),
        Kind("7Z", ".7z", Archive.FORMAT_7ZIP, Archive.FILTER_NONE),
        Kind("TAR", ".tar", Archive.FORMAT_TAR, Archive.FILTER_NONE),
        Kind("TAR.GZ", ".tar.gz", Archive.FORMAT_TAR, Archive.FILTER_GZIP),
        Kind("TAR.XZ", ".tar.xz", Archive.FORMAT_TAR, Archive.FILTER_XZ),
        Kind("TAR.ZST", ".tar.zst", Archive.FORMAT_TAR, Archive.FILTER_ZSTD),
        Kind("TAR.BZ2", ".tar.bz2", Archive.FORMAT_TAR, Archive.FILTER_BZIP2),
    )

    fun archive(s: MixFragment) {
        val files = marked(s)
        if (files.isEmpty()) return
        val c = s.ctx
        val dir = files[0].path.parent ?: return
        val base = if (files.size == 1) files[0].name.let { if (files[0].attributes.isDirectory) it else it.substringBeforeLast('.', it) } else dir.name
        var target = dir
        MixDialog(c, "Archive").apply {
            text(if (files.size == 1) files[0].name else MixFormat.count(files.count { it.attributes.isDirectory }, files.count { !it.attributes.isDirectory }), mc(C.DIM), 12f, top = 0f)
            val name = MixField(c, "Name", base)
            add(name, top = 8f)
            val password = MixField(c, "Password (empty = none)")
            val type = MixDropDown(c, kinds.map { it.title }, MixPrefs.str("archive_kind", "0").toIntOrNull()?.coerceIn(kinds.indices) ?: 0) { i ->
                password.visibility = if (kinds[i].password) android.view.View.VISIBLE else android.view.View.GONE
            }
            add(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(c.mixText("Type", 13.5f, mc(C.POPUP_TEXT), true))
                addView(type, lp(WRAP, WRAP).apply { marginStart = c.dp(10) })
            }, top = 8f)
            password.visibility = if (kinds[type.selected].password) android.view.View.VISIBLE else android.view.View.GONE
            add(password, top = 4f)
            var each = false
            var away = false
            if (files.size > 1) check("One archive for each item", false, left = true) { each = it }
            check("Delete the files afterwards", false, "They go to the recycle bin when the archive is ready", left = true) { away = it }
            val where = text("To: " + MixPlace.long(target), mc(C.ACCENT), 12.5f, true)
            where.setOnClickListener {
                MixPicker.show(c, "Choose a folder", target) {
                    target = it
                    where.text = "To: " + MixPlace.long(it)
                }
            }
            button("Cancel")
            button("Archive") {
                val k = kinds[type.selected]
                MixPrefs.putStr("archive_kind", type.selected.toString())
                val pass = password.value.takeIf { it.isNotEmpty() && k.password }
                val app = c.applicationContext
                val groups: List<Pair<String, List<Path>>> = if (each) files.map { f -> (if (f.attributes.isDirectory) f.name else f.name.substringBeforeLast('.', f.name)) to listOf(f.path) }
                else listOf(name.value.trim().ifEmpty { base } to files.map { it.path })
                MixStat.load({ groups.map { (n, l) -> free(target, n.removeSuffix(k.ext) + k.ext) to l } }) { list ->
                    if (list == null) s.say("This folder can't be used") else list.forEach { (p, l) ->
                        FileJobService.archive(l.sortedBy { it.toUri() }, p, k.format, k.filter, pass, app)
                        if (away) MixAfter.binWhenThere(p, l)
                    }
                }
                done(s)
            }
            show()
            name.focus()
        }
    }

    fun extract(s: MixFragment) {
        val files = marked(s).filter { it.isArchiveFile || it.path.isArchivePath }
        if (files.isEmpty()) return
        val c = s.ctx
        val here = files[0].path.let { if (it.isArchivePath) it.archiveFile.parent else it.parent } ?: return
        // things marked inside an opened archive are simply copied out
        val inside = files[0].path.isArchivePath
        MixDialog(c, if (files.size == 1) "Extract \"${files[0].name}\"" else "Extract ${files.size} items").apply {
            text("To", bold = true)
            val places = if (inside) listOf("The archive's folder", "New folder", "…") else listOf("Current folder", "New folder (name of the archive)", "…")
            val where = MixRadioGroup(c, places, MixPrefs.str("extract_to", "1").toIntOrNull()?.coerceIn(0, 2) ?: 1)
            add(where, top = 2f)
            button("Cancel")
            button("Extract") {
                MixPrefs.putStr("extract_to", where.selected.toString())
                val app = c.applicationContext
                fun out(target: Path, own: Boolean) {
                    if (inside) {
                        MixTasks.run(files.map { it.path }, false, target, app)
                        return
                    }
                    for (f in files) {
                        val root = f.path.createArchiveRootPath()
                        if (own) MixTasks.run(listOf(root), false, target, app)
                        else MixStat.load({ children(root) }) { l -> if (l.isNullOrEmpty()) s.say("\"${f.name}\" can't be opened or is empty") else MixTasks.run(l, false, target, app) }
                    }
                }
                when (where.selected) {
                    0 -> out(here, false)
                    1 -> if (inside) c.askText("New folder", "Enter The Name", files[0].path.archiveFile.name.substringBeforeLast('.'), "Extract") { n ->
                        val t = here.resolve(n.trim().ifEmpty { "New folder" })
                        MixStat.load({ Files.createDirectories(t); t }) { if (it != null) out(it, false) }
                    } else out(here, true)
                    else -> MixPicker.show(c, "Extract to…", here) { out(it, false) }
                }
                done(s)
            }
            show()
        }
    }

    // ------------------------------------------------------------------ the rest

    fun share(s: MixFragment) {
        val files = marked(s)
        if (files.any { it.attributes.isDirectory }) {
            MixStat.load({
                val out = ArrayList<Pair<Path, MimeType>>()
                for (f in files) if (!f.attributes.isDirectory) out.add(f.path to f.mimeType) else children(f.path).filter { !Files.isDirectory(it) }.forEach { out.add(it to MimeType.guessFromPath(it.toString())) }
                out.take(500)
            }) { l -> if (l.isNullOrEmpty()) s.say("Nothing to share") else MixWindows.share(s.ctx, l) }
        } else {
            MixWindows.share(s.ctx, files.map { it.path to it.mimeType })
        }
        done(s)
    }

    fun bookmark(c: Context, path: Path, name: String? = null) {
        if (Settings.BOOKMARK_DIRECTORIES.valueCompat.any { it.path == path }) {
            c.say("It is already in the bookmarks")
            return
        }
        BookmarkDirectories.add(BookmarkDirectory(name, path))
        c.say("Added to Bookmarks")
    }

    /** Icon on the phone's home screen. */
    fun shortcut(c: Context, path: Path, mime: MimeType) {
        val dir = mime == MimeType.DIRECTORY
        val info = ShortcutInfoCompat.Builder(c, path.toString()).setShortLabel(path.name).setIntent(
            if (dir) FileListActivity.createViewIntent(path).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            else OpenFileActivity.createIntent(path, mime),
        ).setIcon(IconCompat.createWithResource(c, if (dir) R.mipmap.directory_shortcut_icon else R.mipmap.file_shortcut_icon)).build()
        runCatching { ShortcutManagerCompat.requestPinShortcut(c, info, null) }.onFailure { c.say("The launcher doesn't allow this") }
    }

    fun addTo(s: MixFragment, items: List<Pair<Path, MimeType>>, anchor: android.view.View) {
        val c = s.ctx
        MixPopup.show(anchor, listOf(
            MixItem("Bookmarks", R.drawable.mix_ic_favorite) { items.forEach { bookmark(c, it.first) }; s.pane?.clearMarks() },
            MixItem("Home", R.drawable.mix_ic_home) { items.forEach { MixHome.addShortcut(it.first) }; s.say("Added to Home"); s.pane?.clearMarks() },
            MixItem("Home screen", R.drawable.mix_ic_phone_android) { items.take(1).forEach { shortcut(c, it.first, it.second) }; s.pane?.clearMarks() },
        ))
    }

    fun setAs(s: MixFragment, f: FileItem) {
        val mime = f.mimeType.value
        if (mime.startsWith("audio/")) {
            MixDialog(s.ctx, "Set as").apply {
                for ((t, k) in listOf("Ringtone" to 1, "Notification" to 2, "Alarm" to 4)) row(t) {
                    dismiss()
                    MixSound.use(s.ctx, f.path.toString(), k)
                }
                show()
            }
        } else {
            MixWindows.launch(s.ctx, Intent.createChooser(
                Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(f.path.fileProviderUri, mime).putExtra("mimeType", mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Set as",
            ))
        }
        done(s)
    }

    fun edit(s: MixFragment, f: FileItem) {
        val i = Intent(Intent.ACTION_EDIT).setDataAndType(f.path.fileProviderUri, f.mimeType.value)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val own = MixViewer.forFile(f, extras(s, f)).firstOrNull { it.id == "text" }
        if (own != null) own.open(s.ctx, f) else MixWindows.launch(s.ctx, Intent.createChooser(i, "Edit"))
        done(s)
    }

    fun terminal(c: Context, dir: String) = MixShell.openTerminal(c, dir)

    fun paths(files: List<Path>) = files.joinToString("\n") { it.toUserFriendlyString() }

    fun appInfo(c: Context, pkg: String) = MixWindows.launch(c, Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))

    @Suppress("DEPRECATION")
    fun uninstall(c: Context, pkg: String) = MixWindows.launch(c, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)))

    fun icon(c: Context, pkg: String): Drawable? = runCatching { c.packageManager.getApplicationIcon(pkg) }.getOrNull()

    fun restore(s: MixFragment) {
        val n = Mod69Bin.restore(marked(s).map { it.path }, s.ctx)
        s.say("Restoring $n")
        done(s)
    }

    val binPath: Path get() = Paths.get(Mod69Bin.root.absolutePath)
}
