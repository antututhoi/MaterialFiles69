package me.zhanghai.android.files.mix69

import android.os.Handler
import android.os.Looper
import androidx.annotation.DrawableRes
import java.io.File
import java8.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.ftp.isFtpPath
import me.zhanghai.android.files.provider.linux.isLinuxPath

/**
 * What a folder row shows besides the date: how many things are inside, how big it is, a small picture of the first
 * photo / video, a symbol (camera, music ...) or the icon of the app the folder belongs to.
 * Everything is counted in the background; the newest request is served first, so the rows on screen fill first.
 */
object MixFolder {
    class Info(
        /** direct children, -1 = could not be read */
        val count: Int,
        /** all files inside and their size; -1 = not counted (too many) */
        val files: Int,
        val size: Long,
        /** place of the picture / video that stands for the folder */
        val preview: String?,
        /** package name of the app this folder belongs to */
        val app: String?,
        /** what is mostly inside: a [MixCategory] id or null */
        val kind: String? = null,
    ) {
        var age = 0
    }

    private val main = Handler(Looper.getMainLooper())

    private val queue = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = super.offerFirst(e)
    }
    private val pool = ThreadPoolExecutor(3, 3, 5, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }

    /** folders of clouds and servers have their own queue */
    private val farQueue = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = super.offerFirst(e)
    }
    private val farPool = ThreadPoolExecutor(4, 4, 5, TimeUnit.SECONDS, farQueue).apply { allowCoreThreadTimeOut(true) }

    /** what was found in cloud folders is kept between starts */
    private val kept by lazy { application.getSharedPreferences("mix_folders", android.content.Context.MODE_PRIVATE) }

    /** goes up with every "Refresh": older answers are still shown, but asked for again */
    @Volatile
    private var age = 0

    private val cache = object : LinkedHashMap<String, Info>(256, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Info>) = size > 3000
    }

    private fun key(f: FileItem) = "${MixPlace.of(f.path)}|${f.attributes.lastModifiedTime().toMillis()}|${MixPrefs.moreDetails}|${MixPrefs.folderPreview}"

    /** Can be a little old, see [isFresh]. */
    fun cached(f: FileItem): Info? {
        val k = key(f)
        synchronized(cache) { cache[k] }?.let { return it }
        if (f.path.isLinuxPath) return null
        return kept.getString(k, null)?.let { parse(it) }?.also { i ->
            i.age = age
            synchronized(cache) { cache[k] = i }
        }
    }

    fun isFresh(i: Info?) = i != null && i.age == age

    fun forget() {
        age++
    }

    fun clear() {
        synchronized(cache) { cache.clear() }
        kept.edit().clear().apply()
    }

    /** [wanted] = is the row still on screen? [done] runs on the main thread. */
    fun load(f: FileItem, wanted: () -> Boolean = { true }, done: (Info) -> Unit) {
        val k = key(f)
        synchronized(cache) { cache[k] }?.takeIf { isFresh(it) }?.let {
            done(it)
            return
        }
        val linux = f.path.isLinuxPath
        // FTP has one connection only, it is needed for the open folder
        if (!linux && f.path.isFtpPath) return
        (if (linux) pool else farPool).execute {
            val old = synchronized(cache) { cache[k] }
            if (!wanted()) return@execute
            val info = old?.takeIf { isFresh(it) } ?: run {
                val now = age
                val new = if (linux) read(File(f.path.toString())) else far(f.path)
                // no connection right now: what was known before is better than nothing
                (if (new.count < 0 && old != null) old else new).also { i ->
                    i.age = now
                    synchronized(cache) { cache[k] = i }
                    if (!linux && new.count >= 0) keep(k, new)
                }
            }
            main.post { done(info) }
        }
    }

    private fun keep(k: String, i: Info) = kept.edit().run {
        val all = kept.all.keys
        if (all.size > 3000) all.take(800).forEach { remove(it) }
        putString(k, "${i.count}\n${i.kind.orEmpty()}\n${i.preview.orEmpty()}")
        apply()
    }

    private fun parse(t: String): Info? {
        val p = t.split('\n')
        return Info(p.getOrNull(0)?.toIntOrNull() ?: return null, -1, -1, p.getOrNull(2)?.ifEmpty { null }, null, p.getOrNull(1)?.ifEmpty { null })
    }

    private fun ext(n: String) = n.substringAfterLast('.', "").lowercase()

    private val kinds = listOf(MixCategory.IMAGE, MixCategory.VIDEO, MixCategory.AUDIO, MixCategory.DOCUMENT, MixCategory.ARCHIVE, MixCategory.APK)
    private val kindOf: Map<String, String> = HashMap<String, String>().apply { for (k in kinds) MixCategory.extensions[k].orEmpty().forEach { putIfAbsent(it, k) } }

    /** What most of the files are. */
    private fun kind(names: List<String>): String? =
        names.mapNotNull { if (it.startsWith(".")) null else kindOf[ext(it)] }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    /** The first picture, else the first video, else the first app. */
    private fun cover(names: List<String>): String? {
        val seen = names.filter { !it.startsWith(".") }
        return seen.filter { ext(it) in pictures }.minOrNull() ?: seen.filter { ext(it) in videos }.minOrNull() ?: seen.filter { ext(it) == "apk" }.minOrNull()
    }

    private val pictures = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "avif", "bmp")
    private val videos = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp")

    /** A folder in a cloud, on a server or inside an archive: one look at the names. */
    private fun far(dir: Path): Info {
        val names = ArrayList<String>()
        val ok = runCatching { dir.newDirectoryStream().use { d -> for (p in d) { names.add(p.name); if (names.size >= 5000) break } } }.isSuccess
        if (!ok) return Info(-1, -1, -1, null, null)
        val some = names.take(1500)
        val pic = if (MixPrefs.folderPreview && ".nopreview" !in names) cover(some) else null
        return Info(names.size, -1, -1, pic?.let { MixPlace.of(dir.resolve(it)) }, null, kind(some))
    }

    private fun read(dir: File): Info {
        val names = dir.list() ?: return Info(-1, -1, -1, null, app(dir))
        val some = if (names.size > 1500) names.take(1500) else names.asList()
        var preview: String? = null
        if (MixPrefs.folderPreview && !File(dir, ".nopreview").exists()) preview = cover(some)?.let { File(dir, it).path }
        var files = -1
        var size = -1L
        if (MixPrefs.moreDetails) {
            val c = Counter(System.currentTimeMillis() + 700)
            if (c.walk(dir, names)) {
                files = c.files
                size = c.size
            }
        }
        return Info(names.size, files, size, preview, app(dir), kind(some))
    }

    private class Counter(val until: Long) {
        var files = 0
        var size = 0L

        fun walk(dir: File, names: Array<String>? = null): Boolean {
            for (n in names ?: dir.list() ?: return true) {
                val f = File(dir, n)
                if (f.isDirectory) {
                    if (!walk(f)) return false
                } else {
                    files++
                    size += f.length()
                }
                if (files > 20000 || (files and 31 == 0 && System.currentTimeMillis() > until)) return false
            }
            return true
        }
    }

    // ---- symbols of well-known folders

    /** Symbol for "Folder media symbols", or 0. */
    @DrawableRes
    fun symbol(f: FileItem, info: Info?): Int {
        if (!MixPrefs.mediaSymbols) return 0
        when (info?.kind) {
            MixCategory.IMAGE -> return R.drawable.mix_ic_image
            MixCategory.VIDEO -> return R.drawable.mix_ic_videocam
            MixCategory.AUDIO -> return R.drawable.mix_ic_music_note
            MixCategory.DOCUMENT -> return R.drawable.mix_ic_description
            MixCategory.ARCHIVE -> return R.drawable.mix_ic_inventory_2
            MixCategory.APK -> return R.drawable.mix_ic_android
        }
        val p = f.path.toString().substringBeforeLast('/')
        // only the phone's standard folders (directly in a storage) and what is usually inside DCIM / Pictures
        val top = p == "/storage/emulated/0" || Regex("/storage/[^/]+").matches(p) || p.endsWith("/DCIM") || p.endsWith("/Pictures")
        if (!top) return 0
        return when (f.name.lowercase()) {
            "dcim", "pictures", "camera", "screenshots", "photos", "images", "wallpapers" -> R.drawable.mix_ic_image
            "movies", "video", "videos", "screen recordings" -> R.drawable.mix_ic_videocam
            "music", "ringtones", "alarms", "notifications", "podcasts", "recordings", "audio" -> R.drawable.mix_ic_music_note
            "documents", "audiobooks", "books", "ebooks" -> R.drawable.mix_ic_description
            "download", "downloads" -> R.drawable.mix_ic_download
            else -> 0
        }
    }

    // ---- which app a folder belongs to

    private val byLabel = ConcurrentHashMap<String, String>()

    @Volatile
    private var labelsReady = false

    /** Reads the names of all installed apps once; [done] = rows may be drawn again. */
    fun loadApps(done: () -> Unit) {
        if (labelsReady || !MixPrefs.mediaSymbols) return
        labelsReady = true
        Thread({
            runCatching {
                val pm = application.packageManager
                for (a in pm.getInstalledApplications(0)) {
                    if (pm.getLaunchIntentForPackage(a.packageName) == null) continue
                    val label = a.loadLabel(pm).toString().lowercase()
                    if (label.length > 2) byLabel[label] = a.packageName
                }
            }
            synchronized(cache) { cache.clear() }
            main.post(done)
        }, "mix-app-names").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private val plain = setOf(
        "android", "music", "movies", "pictures", "download", "downloads", "documents", "dcim", "alarms", "notifications", "podcasts", "ringtones",
        "recordings", "audiobooks", "camera", "files", "gallery", "backup", "data", "settings", "clock", "phone", "messages", "photos",
    )

    private fun app(dir: File): String? {
        val n = dir.name.trimStart('.').lowercase()
        if (n.isEmpty() || n in plain) return null
        return byLabel[n]
    }
}
