package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java8.nio.file.Files
import java8.nio.file.Paths
import java8.nio.file.StandardCopyOption
import java.io.File
import me.zhanghai.android.files.R
import me.zhanghai.android.files.coil.AppIconPackageName
import me.zhanghai.android.files.file.MimeType

/** Category "App": every installed app with its icon; tap = what can be done with it. */
class MixApps(private val s: MixFragment, private val pane: MixPane) : MixPage {
    private val c: Context = s.ctx

    class App(val pkg: String, val name: String, val apk: String, val splits: List<String>, val size: Long, val time: Long, val system: Boolean, val version: String)

    private var rows: List<Any> = emptyList()
    private val layout = GridLayoutManager(c, 4)
    private val adapter = Rows()
    private val list = RecyclerView(c).apply {
        layoutManager = layout
        adapter = this@MixApps.adapter
        overScrollMode = View.OVER_SCROLL_NEVER
        itemAnimator = null
        setBackgroundColor(mc(C.BG))
    }
    override val view: View get() = list
    private var closed = false

    override val summary: String get() = if (loaded == null) "Loading…" else rows.filterIsInstance<App>().let { l -> "${l.size} apps, ${MixFormat.size(l.sumOf { it.size })}" }

    init {
        layout.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (rows.getOrNull(position) is MixAdapter.Head) layout.spanCount else 1
        }
        MixDrag.target(list, { null }) { _, _ -> }
        if (loaded != null) relook()
        reload()
    }

    override fun close() {
        closed = true
    }

    private val mode get() = MixStore.mode(s.tab.place)

    override fun reload() {
        MixStat.load({ read(c) }) { l ->
            if (l != null) loaded = l
            if (!closed) {
                relook()
                s.changed(pane)
            }
        }
    }

    override fun relook() {
        val w = (if (pane.view.width > 0) pane.view.width else c.resources.displayMetrics.widthPixels) / c.resources.displayMetrics.density
        val grid = mode == MixMode.GRID || mode == MixMode.GALLERY
        layout.spanCount = if (grid) (w / 98).toInt().coerceAtLeast(3) else if (mode == MixMode.WRAPPED) 2 else 1
        val word = s.tab.filter
        val hit = MixMatch.of(word, MixPrefs.filterMode)
        val order = MixStore.order(MixPlace.ofCategory(MixCategory.APP))
        val apps = loaded.orEmpty().filter { a -> (kind == kinds[0] || a.system == (kind == kinds[2])) && (word.isEmpty() || hit(a.name) || hit(a.pkg)) }
        val name = compareBy<App, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val sorted = when (order) {
            MixOrder.NAME_UP, MixOrder.TYPE_UP -> apps.sortedWith(name)
            MixOrder.NAME_DOWN, MixOrder.TYPE_DOWN -> apps.sortedWith(name.reversed())
            MixOrder.SIZE_UP -> apps.sortedBy { it.size }
            MixOrder.SIZE_DOWN -> apps.sortedByDescending { it.size }
            MixOrder.DATE_UP -> apps.sortedBy { it.time }
            MixOrder.DATE_DOWN -> apps.sortedByDescending { it.time }
            MixOrder.SHUFFLED -> apps.shuffled()
        }
        val now = System.currentTimeMillis()
        rows = if (order == MixOrder.DATE_DOWN || order == MixOrder.DATE_UP) {
            sorted.groupBy { MixStore.dateSection(it.time, now) }.flatMap { (t, l) -> listOf<Any>(MixAdapter.Head(t, l.size)) + l }
        } else sorted
        adapter.notifyDataSetChanged()
    }

    private fun window(a: App) {
        MixDialog(c, a.name, MixOps.icon(c, a.pkg)).apply {
            MixApk.installedInfo(c, a.pkg)?.let { MixApk.body(this, it, it, a.apk) }
            text("${MixFormat.size(a.size)}   ${MixFormat.dateLong(a.time)}", mc(C.DIM), 12f)
            row("Save the app package (Backup)", if (a.splits.isEmpty()) null else "It comes in ${a.splits.size + 1} parts; they are saved together as .apks", R.drawable.mix_ic_save) {
                dismiss()
                save(listOf(a))
            }
            row("Share", null, R.drawable.mix_ic_share) {
                dismiss()
                MixWindows.share(c, listOf(Paths.get(a.apk) to MimeType.APK))
            }
            row("Look inside the package", null, R.drawable.mix_ic_folder_open) {
                dismiss()
                File(a.apk).parent?.let { s.go(it) }
            }
            if (!a.system) button("Uninstall") { MixOps.uninstall(c, a.pkg) }
            button("OK")
            show()
        }
    }

    private fun save(apps: List<App>) {
        val dir = File("/storage/emulated/0/Backup/Apps")
        c.say("Saving…")
        MixStat.load({
            dir.mkdirs()
            for (a in apps) {
                val name = "${a.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}_${a.version}"
                if (a.splits.isEmpty()) Files.copy(Paths.get(a.apk), Paths.get(File(dir, "$name.apk").path), StandardCopyOption.REPLACE_EXISTING)
                else java.util.zip.ZipOutputStream(File(dir, "$name.apks").outputStream().buffered()).use { z ->
                    z.setLevel(0)
                    for (p in listOf(a.apk) + a.splits) {
                        z.putNextEntry(java.util.zip.ZipEntry(File(p).name))
                        File(p).inputStream().use { it.copyTo(z) }
                        z.closeEntry()
                    }
                }
            }
            apps.size
        }) { n -> c.say(if (n == null) "It could not be saved" else "Saved in Backup/Apps") }
    }

    private fun held(v: View, a: App) = MixPopup.show(v, listOfNotNull(
        c.packageManager.getLaunchIntentForPackage(a.pkg)?.let { i -> MixItem("Launch") { MixWindows.launch(c, i) } },
        MixItem("App info") { MixOps.appInfo(c, a.pkg) },
        MixItem("Backup") { save(listOf(a)) },
        MixItem("Copy name") { MixWindows.copyText(c, a.pkg) },
        MixItem("Play Store") { MixWindows.launch(c, Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${a.pkg}"))) },
        if (a.system) null else MixItem("Uninstall") { MixOps.uninstall(c, a.pkg) },
    ))

    private inner class H(val row: LinearLayout, val icon: ImageView, val name: TextView, val line: TextView) : RecyclerView.ViewHolder(row)

    private inner class Rows : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is MixAdapter.Head) 9 else if (mode == MixMode.GRID || mode == MixMode.GALLERY) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
            if (type == 9) return object : RecyclerView.ViewHolder(MixHead(c).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) }) {}
            val icon = ImageView(c)
            val name = c.mixText("", if (type == 1) 11.5f else 13.5f, mc(C.TEXT), true, 2)
            val line = c.mixText("", 11f, mc(C.DIM)).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }
            val row = LinearLayout(c).apply {
                layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
                background = pressBg()
                if (type == 1) {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(c.dp(5), c.dp(11), c.dp(5), c.dp(8))
                    addView(icon, lp(c.dp(48), c.dp(48)))
                    name.gravity = Gravity.CENTER
                    name.minLines = 2
                    addView(name, lp(MATCH, WRAP).apply { topMargin = c.dp(6) })
                } else {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = c.dp(53)
                    setPadding(c.dp(12), 0, c.dp(10), 0)
                    addView(icon, lp(c.dp(37), c.dp(37)))
                    addView(LinearLayout(c).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(name)
                        addView(line, lp(WRAP, WRAP).apply { topMargin = c.dp(2) })
                    }, lp(0, WRAP, 1f).apply { marginStart = c.dp(12) })
                }
            }
            return H(row, icon, name, line)
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val x = rows[position]
            if (x is MixAdapter.Head) {
                (h.itemView as MixHead).apply {
                    title.text = x.title.uppercase()
                    count.text = x.count.toString()
                }
                return
            }
            x as App
            h as H
            h.icon.load(AppIconPackageName(x.pkg))
            h.name.text = x.name
            h.line.text = "${MixFormat.size(x.size)} | ${x.pkg}"
            h.row.contentDescription = x.name
            h.row.setOnClickListener { window(x) }
            h.row.setOnLongClickListener {
                held(it, x)
                true
            }
        }
    }

    companion object {
        val kinds = listOf("ALL", "USER APP", "SYSTEM APP")
        var kind: String
            get() = MixPrefs.str("app_kind", kinds[0])
            set(v) = MixPrefs.putStr("app_kind", v)
        private var loaded: List<App>? = null

        private fun read(c: Context): List<App> {
            val pm = c.packageManager
            @Suppress("DEPRECATION")
            val packages = pm.getInstalledPackages(0)
            return packages.mapNotNull { p: PackageInfo ->
                val a = p.applicationInfo ?: return@mapNotNull null
                val apk = a.publicSourceDir ?: return@mapNotNull null
                val splits = a.splitPublicSourceDirs?.toList().orEmpty()
                App(
                    p.packageName, a.loadLabel(pm).toString(), apk, splits, File(apk).length() + splits.sumOf { File(it).length() }, p.lastUpdateTime,
                    a.flags and ApplicationInfo.FLAG_SYSTEM != 0, p.versionName.orEmpty(),
                )
            }
        }

        /** "2.09 GiB | 224" for the Home page */
        fun stat(c: Context): String {
            val l = loaded ?: read(c).also { loaded = it }
            return "${MixFormat.size(l.sumOf { it.size })} | ${l.size}"
        }
    }
}
