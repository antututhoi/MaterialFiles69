package me.zhanghai.android.files.mix69

import android.os.Handler
import android.os.Looper
import androidx.annotation.DrawableRes
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.name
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
        val preview: String?,
        /** package name of the app this folder belongs to */
        val app: String?,
    )

    private val main = Handler(Looper.getMainLooper())

    private val queue = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = super.offerFirst(e)
    }
    private val pool = ThreadPoolExecutor(3, 3, 5, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }

    private val cache = object : LinkedHashMap<String, Info>(256, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Info>) = size > 3000
    }

    private fun key(f: FileItem) = "${f.path}|${f.attributes.lastModifiedTime().toMillis()}|${MixPrefs.moreDetails}|${MixPrefs.folderPreview}"

    fun cached(f: FileItem): Info? = synchronized(cache) { cache[key(f)] }

    fun forget() = synchronized(cache) { cache.clear() }

    /** [done] runs on the main thread. */
    fun load(f: FileItem, done: (Info) -> Unit) {
        val k = key(f)
        synchronized(cache) { cache[k] }?.let {
            done(it)
            return
        }
        if (!f.path.isLinuxPath) return
        pool.execute {
            val info = synchronized(cache) { cache[k] } ?: read(File(f.path.toString())).also { synchronized(cache) { cache[k] = it } }
            main.post { done(info) }
        }
    }

    private val pictures = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "avif", "bmp")
    private val videos = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp")

    private fun read(dir: File): Info {
        val names = dir.list() ?: return Info(-1, -1, -1, null, app(dir))
        var preview: String? = null
        if (MixPrefs.folderPreview && !File(dir, ".nopreview").exists()) {
            val some = if (names.size > 1500) names.take(1500) else names.asList()
            val pic = some.filter { it.substringAfterLast('.', "").lowercase() in pictures && !it.startsWith(".") }.minOrNull()
                ?: some.filter { it.substringAfterLast('.', "").lowercase() in videos && !it.startsWith(".") }.minOrNull()
            preview = pic?.let { File(dir, it).path }
        }
        var files = -1
        var size = -1L
        if (MixPrefs.moreDetails) {
            val c = Counter(System.currentTimeMillis() + 700)
            if (c.walk(dir, names)) {
                files = c.files
                size = c.size
            }
        }
        return Info(names.size, files, size, preview, app(dir))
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
    fun symbol(f: FileItem): Int {
        if (!MixPrefs.mediaSymbols) return 0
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
