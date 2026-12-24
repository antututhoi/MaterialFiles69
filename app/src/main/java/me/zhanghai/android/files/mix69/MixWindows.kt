package me.zhanghai.android.files.mix69

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import java8.nio.file.Files
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.asMimeType
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.mod69.Mod69Undo
import me.zhanghai.android.files.provider.common.PosixFileMode
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** The windows of the file screen: add, rename, delete, open with ... */
object MixWindows {
    fun copyText(context: Context, text: String, what: String = "Copied") {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("text", text))
        context.say(what)
    }

    // ------------------------------------------------------------------ add

    private fun names(base: String, ext: String, n: Int, taken: (String) -> Boolean): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (out.size < n) {
            val name = (if (i == 0) base else "$base ($i)") + ext
            if (!taken(name)) out.add(name)
            i++
            if (i > n + 5000) break
        }
        return out
    }

    fun addFolder(context: Context, dir: Path, taken: (String) -> Boolean, done: (Path) -> Unit) {
        MixDialog(context, "Folder", cross = false).apply {
            val name = MixField(context, "Enter The Name", "New folder")
            add(name, top = 6f)
            val mode = MixField(context, "Permissions", "770", number = true)
            val clone = MixField(context, "Clone", "1", number = true).apply { edit.gravity = Gravity.CENTER }
            add(LinearLayout(context).apply {
                if (dir.isLinuxPath) addView(mode, lp(0, WRAP, 1.7f)) else addView(View(context), lp(0, 1, 1.7f))
                addView(clone, lp(0, WRAP, 1f).apply { marginStart = context.dp(12) })
            }, top = 10f)
            button("Cancel")
            button("Add") {
                val n = clone.value.toIntOrNull()?.coerceIn(1, 200) ?: 1
                val text = name.value.trim().trim('/')
                if (text.isEmpty()) return@button
                MixStat.load({
                    // "a/b/c" makes the folders inside each other
                    val list = if (n == 1) listOf(text) else names(text, "", n, taken)
                    val made = list.map { t -> t.split('/').filter { it.isNotBlank() }.fold(dir) { p, s -> p.resolve(s) } }
                    for (p in made) {
                        Files.createDirectories(p)
                        val m = mode.value.toIntOrNull(8)
                        if (m != null && m != 504 && dir.isLinuxPath) runCatching { android.system.Os.chmod(p.toString(), m) }
                    }
                    made.first()
                }) { p -> if (p == null) context.say("The folder could not be made here") else done(p) }
            }
            show()
            name.focus()
        }
    }

    private val kinds = listOf(
        "Text" to ".txt", "Markdown" to ".md", "HTML" to ".html", "XML" to ".xml", "JSON" to ".json", "CSV" to ".csv", "Script" to ".sh", "Empty file" to "",
    )

    fun addFile(context: Context, dir: Path, taken: (String) -> Boolean, done: (Path) -> Unit) {
        MixDialog(context, "File", cross = false).apply {
            val name = MixField(context, "Enter The Name", "New file.txt")
            add(name, top = 6f)
            var ext = ".txt"
            val type = MixDropDown(context, kinds.map { it.first }, 0) { i ->
                val old = name.value
                val base = if (ext.isNotEmpty() && old.endsWith(ext)) old.removeSuffix(ext) else old.substringBeforeLast('.', old)
                ext = kinds[i].second
                name.value = base + ext
            }
            val clone = MixField(context, "Clone", "1", number = true).apply { edit.gravity = Gravity.CENTER }
            add(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                addView(type, lp(0, WRAP, 1.7f))
                addView(clone, lp(0, WRAP, 1f).apply { marginStart = context.dp(12) })
            }, top = 10f)
            button("Cancel")
            button("Add") {
                val n = clone.value.toIntOrNull()?.coerceIn(1, 200) ?: 1
                val text = name.value.trim()
                if (text.isEmpty()) return@button
                val base = text.substringBeforeLast('.', text)
                val e = if (text.contains('.')) "." + text.substringAfterLast('.') else ""
                MixStat.load({
                    val list = if (n == 1) listOf(text) else names(base, e, n, taken)
                    list.map { dir.resolve(it) }.onEach { Files.createFile(it) }.first()
                }) { p -> if (p == null) context.say("The file could not be made here (is there one with this name?)") else done(p) }
            }
            show()
            name.focus(0, 8)
        }
    }

    fun addDatabase(context: Context, dir: Path, done: (Path) -> Unit) {
        MixDialog(context, "Database").apply {
            val name = MixField(context, "Enter The Name", "New file.db")
            add(name, top = 6f)
            button("Cancel")
            button("Add") {
                val p = dir.resolve(name.value.trim().ifEmpty { "New file.db" })
                MixStat.load({
                    check(dir.isLinuxPath && !Files.exists(p))
                    android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(p.toString(), null).use { it.version = 1 }
                    p
                }) { r -> if (r == null) context.say("The database could not be made here") else done(r) }
            }
            show()
            name.focus(0, 8)
        }
    }

    fun addLink(context: Context, dir: Path, choose: ((Path) -> Unit) -> Unit, done: (Path) -> Unit) {
        MixDialog(context, "Shortcut").apply {
            val name = MixField(context, "Enter The Name")
            val target = MixField(context, "Enter The Path")
            add(name, top = 6f)
            add(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                addView(target, lp(0, WRAP, 1f))
                addView(context.iconView(R.drawable.mix_ic_arrow_drop_down, mc(C.ACCENT), 24f, 38f).apply {
                    background = pressBg()
                    setOnClickListener { choose { target.value = it.toString(); if (name.value.isBlank()) name.value = it.name } }
                })
            }, top = 10f)
            text("Links only work where the storage allows them (not on the shared storage of most phones).", mc(C.DIM), 11f)
            button("Cancel")
            button("Add") {
                val p = dir.resolve(name.value.trim().ifEmpty { "Shortcut" })
                val t = target.value.trim()
                MixStat.load({
                    Files.createSymbolicLink(p, java8.nio.file.Paths.get(t))
                    p
                }) { r -> if (r == null) context.say("This storage can't hold shortcuts") else done(r) }
            }
            show()
            name.focus()
        }
    }

    // ------------------------------------------------------------------ rename

    fun rename(context: Context, f: FileItem, taken: (String) -> Boolean, done: (String) -> Unit) {
        val old = f.name
        MixDialog(context, "Rename").apply {
            val name = MixField(context, "Enter The Name", old, multi = old.length > 34)
            add(name, top = 6f)
            button("Cancel")
            button("Rename", keep = true) {
                val new = name.value.trim().replace("\n", "")
                when {
                    new.isEmpty() || new.contains('/') -> context.say("This name can't be used")
                    new == old -> dismiss()
                    !new.equals(old, true) && taken(new) -> context.say("There is already something with this name")
                    else -> {
                        dismiss()
                        done(new)
                    }
                }
            }
            show()
            name.focus(0, if (f.attributes.isDirectory) old.length else old.substringBeforeLast('.', old).length)
        }
    }

    /** Several files: text with tokens, find / replace, letters; shows what comes out. */
    fun renameMany(context: Context, files: List<FileItem>, done: (List<Pair<Path, String>>) -> Unit) {
        val list = files.sortedBy { it.nameCollationKey }
        MixDialog(context, "Rename ${files.size} items", wide = true).apply {
            val pattern = MixField(context, "New name   (tap the words below to put them in)", MixPrefs.str("rename_pattern", "{name}{ext}"))
            add(pattern, top = 4f)
            val tokens = LinearLayout(context)
            val names = listOf("{name}", "{ext}", "{n}", "{n2}", "{n3}", "{date}", "{time}", "{folder}")
            for (t in names) {
                tokens.addView(context.mixText(t, 12f, mc(C.ACCENT), true).apply {
                    setPadding(dp(9), dp(7), dp(9), dp(7))
                    background = pressBg()
                    setOnClickListener {
                        val e = pattern.edit
                        e.text.replace(e.selectionStart.coerceAtLeast(0), e.selectionEnd.coerceAtLeast(0), t)
                    }
                })
            }
            add(context.strip(tokens), context.dp(34))
            val find = MixField(context, "Find")
            val rep = MixField(context, "Replace with")
            add(LinearLayout(context).apply {
                addView(find, lp(0, WRAP, 1f))
                addView(rep, lp(0, WRAP, 1f).apply { marginStart = context.dp(12) })
            }, top = 6f)
            val start = MixField(context, "Count from", "1", number = true)
            val case = MixDropDown(context, listOf("Letters as they are", "small letters", "CAPITALS", "First Letter Big"), 0)
            add(LinearLayout(context).apply {
                gravity = Gravity.BOTTOM
                addView(start, lp(0, WRAP, 1f))
                addView(case, lp(0, WRAP, 1.6f).apply { marginStart = context.dp(12) })
            }, top = 6f)
            var regex = false
            val example = context.mixText("", 11.5f, mc(C.DIM), false, 0).apply { ellipsize = null }
            fun result(): List<String> {
                val from = start.value.toIntOrNull() ?: 1
                val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                val time = java.text.SimpleDateFormat("HH-mm-ss", java.util.Locale.US)
                return list.mapIndexed { i, f ->
                    val full = f.name
                    val dir = f.attributes.isDirectory
                    val ext = if (dir || !full.drop(1).contains('.')) "" else "." + full.substringAfterLast('.')
                    var base = full.removeSuffix(ext)
                    if (find.value.isNotEmpty()) {
                        base = if (regex) runCatching { base.replace(Regex(find.value), rep.value) }.getOrDefault(base) else base.replace(find.value, rep.value)
                    }
                    base = when (case.selected) {
                        1 -> base.lowercase()
                        2 -> base.uppercase()
                        3 -> base.split(' ').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
                        else -> base
                    }
                    val n = from + i
                    val d = java.util.Date(f.attributes.lastModifiedTime().toMillis())
                    pattern.value.replace("{name}", base).replace("{ext}", ext).replace("{n2}", "%02d".format(n)).replace("{n3}", "%03d".format(n))
                        .replace("{n}", n.toString()).replace("{date}", date.format(d)).replace("{time}", time.format(d))
                        .replace("{folder}", f.path.parent?.name.orEmpty())
                }
            }

            fun preview() {
                val r = result()
                example.text = list.indices.take(6).joinToString("\n") { "${list[it].name}  →  ${r[it]}" } + if (list.size > 6) "\n…" else ""
            }
            check("Find is a pattern (regex)", false, left = true) { regex = it; preview() }
            text("Preview", bold = true)
            add(example)
            val watch = object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) = preview()
            }
            listOf(pattern, find, rep, start).forEach { it.edit.addTextChangedListener(watch) }
            preview()
            button("Cancel")
            button("Rename", keep = true) {
                val r = result()
                when {
                    r.any { it.isBlank() || it.contains('/') } -> context.say("A name would be empty or contains /")
                    r.toSet().size != r.size -> context.say("Names would repeat – add {n}")
                    else -> {
                        MixPrefs.putStr("rename_pattern", pattern.value)
                        dismiss()
                        done(list.mapIndexed { i, f -> f.path to r[i] }.filter { it.first.name != it.second })
                    }
                }
            }
            show()
        }
    }

    // ------------------------------------------------------------------ delete

    fun delete(context: Context, files: List<FileItem>, done: () -> Unit) {
        val paths = files.map { it.path }
        val canBin = Mod69Bin.enabled(context) && paths.all { it.isLinuxPath && !Mod69Bin.isInBin(it) }
        MixDialog(context, "Delete").apply {
            text(if (files.size == 1) "Are you sure you want to delete \"${files[0].name}\"?" else "Are you sure you want to delete ${files.size} items?")
            val info = text("…", bold = true, top = 10f)
            val stat = MixStat.count(paths) { s, end ->
                info.text = "${MixFormat.count(s.folders, s.files)} (${MixFormat.size(s.size)})" + if (end) "" else " …"
            }
            var toBin = canBin && MixPrefs.deleteToBin
            if (canBin) {
                check("Move to the recycle bin", toBin, left = true) {
                    toBin = it
                    if (MixPrefs.rememberDelete) MixPrefs.deleteToBin = it
                }
            }
            button("Cancel")
            button("Confirm") {
                stat.stop()
                val sorted = paths.sortedBy { it.toUri() }
                if (!(toBin && Mod69Bin.moveToBin(sorted, context))) FileJobService.delete(sorted, context)
                done()
            }
            dialog.setOnDismissListener { stat.stop() }
            show()
        }
    }

    // ------------------------------------------------------------------ open with

    private fun viewIntent(path: Path, mime: MimeType): Intent = Intent(Intent.ACTION_VIEW).setDataAndType(path.fileProviderUri, mime.value)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        .putExtra("me.zhanghai.android.files.extra.PATH_URI", path.toUri().toString())

    private fun assoc(name: String) = "open_" + name.substringAfterLast('.', "").lowercase()

    /** The app picked with "Remember" for this kind of file. */
    fun remembered(name: String): ComponentName? = MixPrefs.str(assoc(name)).ifEmpty { null }?.let { ComponentName.unflattenFromString(it) }

    fun forget(name: String) = MixPrefs.putStr(assoc(name), null)

    fun openWith(
        context: Context, f: FileItem, extras: (Intent) -> Intent, internal: List<MixViewer.Entry>, mime: MimeType = f.mimeType,
        apk: ((MixDialog) -> Unit)? = null,
    ) {
        val pm = context.packageManager
        val intent = extras(viewIntent(f.path, mime))
        MixDialog(context, "Open with").apply {
            apk?.invoke(this)
            var remember = false
            var noRecent = false
            fun start(c: ComponentName) {
                dismiss()
                if (remember) MixPrefs.putStr(assoc(f.name), c.flattenToString())
                launch(context, Intent(intent).setComponent(c).apply { if (noRecent) addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NEW_TASK) })
            }
            for (e in internal) {
                app(context, this, context.mixIcon(e.icon, mc(C.ACCENT)), e.title, "69-Material Files", "") {
                    dismiss()
                    e.open(context, f)
                }
            }
            val holder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            add(holder)
            MixStat.load({
                query(pm, intent).filter { it.activityInfo.packageName != context.packageName || it.activityInfo.name.contains("FileListActivity") }
                    .sortedBy { it.loadLabel(pm).toString().lowercase() }
                    .map { App(it.loadIcon(pm), it.loadLabel(pm).toString(), it.activityInfo.applicationInfo.loadLabel(pm).toString(), it.activityInfo) }
            }) { apps ->
                apps.orEmpty().forEach { a ->
                    holder.addView(appRow(context, a.icon, a.label, a.app, a.info.name.substringAfterLast('.')) { start(ComponentName(a.info.packageName, a.info.name)) })
                }
                if (apps.isNullOrEmpty() && internal.isEmpty()) holder.addView(context.mixText("No app can open this file. Try OPEN AS…", 13f, mc(C.DIM), true, 3))
            }
            check("Do not show in recent activity", false, left = true) { noRecent = it }
            check("Remember", false, left = true) { remember = it }
            if (remembered(f.name) != null) {
                button("Forget") {
                    forget(f.name)
                    context.say("Asks again next time")
                }
            }
            button("Open as…") { openAs(context, f, extras) }
            show()
        }
    }

    private class App(val icon: Drawable, val label: String, val app: String, val info: android.content.pm.ActivityInfo)

    private fun query(pm: PackageManager, i: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
        else @Suppress("DEPRECATION") pm.queryIntentActivities(i, if (Build.VERSION.SDK_INT >= 23) PackageManager.MATCH_ALL else 0)

    private fun app(context: Context, d: MixDialog, icon: Drawable, label: String, app: String, activity: String, click: () -> Unit) {
        d.add(appRow(context, icon, label, app, activity, click))
    }

    fun appRow(context: Context, icon: Drawable, label: String, app: String, activity: String, click: () -> Unit): View = with(context) {
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(5))
            background = pressBg()
            addView(ImageView(context).apply { setImageDrawable(icon) }, lp(dp(37), dp(37)))
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(mixText(label, 13f, mc(C.POPUP_TEXT), true))
                    if (app.isNotEmpty()) addView(mixText(app, 10.5f, mc(C.DIM), true))
                    if (activity.isNotEmpty()) addView(mixText(activity, 10.5f, mc(C.DIM), true))
                },
                lp(0, WRAP, 1f).apply { marginStart = dp(12) },
            )
            setOnClickListener { click() }
        }
    }

    fun openAs(context: Context, f: FileItem, extras: (Intent) -> Intent) {
        MixDialog(context, "Open as…").apply {
            for ((t, m) in listOf("Text" to "text/plain", "Image" to "image/*", "Audio" to "audio/*", "Video" to "video/*", "Archive" to "application/zip", "All" to "*/*")) {
                row(t) {
                    dismiss()
                    openWith(context, f, extras, MixViewer.forType(m, f, extras), m.asMimeType())
                }
            }
            show()
        }
    }

    fun launch(context: Context, intent: Intent) {
        try {
            if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            context.say(if (e is android.content.ActivityNotFoundException) "No app for this" else e.message ?: "Could not open it")
        }
    }

    fun view(context: Context, path: Path, mime: MimeType, extras: (Intent) -> Intent, to: ComponentName? = null) =
        launch(context, extras(viewIntent(path, mime)).apply { to?.let { component = it } })

    // ------------------------------------------------------------------ share

    fun share(context: Context, files: List<Pair<Path, MimeType>>, action: String = Intent.ACTION_SEND) {
        if (files.isEmpty()) return
        val uris = ArrayList<Uri>(files.map { it.first.fileProviderUri })
        val types = files.map { it.second.value }.distinct()
        val type = when {
            types.size == 1 -> types[0]
            types.map { it.substringBefore('/') }.distinct().size == 1 -> types[0].substringBefore('/') + "/*"
            else -> "*/*"
        }
        val i = if (uris.size == 1) Intent(action).setType(type).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        launch(context, Intent.createChooser(i, null))
    }

    fun undoRename(path: Path, new: String) {
        if (MixPrefs.undo) Mod69Undo.rename(path, new)
    }

    /** chmod for one or more files on the phone */
    fun permissions(context: Context, path: Path, done: () -> Unit) {
        val now = runCatching { android.system.Os.stat(path.toString()).st_mode and 0xFFF }.getOrDefault(0)
        MixDialog(context, "Permissions").apply {
            var mode = now
            val out = text("", mc(C.ACCENT), 15f, true)
            val names = listOf("Read", "Write", "Execute")
            fun show() {
                out.text = "%03o   ".format(mode) + PosixFileMode.fromInt(mode).let { s ->
                    buildString { for (i in 8 downTo 0) append(if (mode shr i and 1 == 1) "rwxrwxrwx"[8 - i] else '-') } + if (s.isEmpty()) "" else ""
                }
            }
            for ((g, who) in listOf("Owner", "Group", "Others").withIndex()) {
                text(who, bold = true)
                add(LinearLayout(context).apply {
                    for (k in 0..2) {
                        val bit = 1 shl (8 - g * 3 - k)
                        addView(MixCheckRow(context, names[k], mode and bit != 0, null, true) { on ->
                            mode = if (on) mode or bit else mode and bit.inv()
                            show()
                        }, lp(0, WRAP, 1f))
                    }
                })
            }
            show()
            button("Cancel")
            button("Save") {
                MixStat.load({ android.system.Os.chmod(path.toString(), mode) }) {
                    context.say(if (it == null) "The phone doesn't allow this here" else "Saved")
                    done()
                }
            }
            this.show()
        }
    }

    fun toast(activity: Activity, text: String) = activity.say(text)
}
