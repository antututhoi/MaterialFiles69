package me.zhanghai.android.files.mix69

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.file.isVideo
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** "More details": picture size, length of a video, artist of a song, first words of a text. Only for files on the phone. */
object MixMore {
    private val main = Handler(Looper.getMainLooper())
    private val queue = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = super.offerFirst(e)
    }
    private val pool = ThreadPoolExecutor(2, 2, 5, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }
    private val cache = object : LinkedHashMap<String, String>(256, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 3000
    }
    private val songs = setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "aac", "wma", "mka", "amr")
    private val texts = setOf("txt", "md", "json", "xml", "html", "htm", "csv", "log", "ini", "conf", "sh", "py", "kt", "java", "js", "css", "bat", "ps1", "yml", "yaml", "toml", "srt", "lrc")

    private fun kind(f: FileItem): Int {
        val ext = f.name.substringAfterLast('.', "").lowercase()
        return when {
            f.mimeType.isImage -> 1
            f.mimeType.isVideo -> 2
            ext in songs -> 3
            ext in texts -> 4
            else -> 0
        }
    }

    private fun key(f: FileItem) = "${f.path}|${f.attributes.lastModifiedTime().toMillis()}|${f.attributes.size()}"

    fun cached(f: FileItem): String? = synchronized(cache) { cache[key(f)] }

    /** [done] runs on the main thread, only when there is something to show. */
    fun load(f: FileItem, done: (String) -> Unit) {
        if (!MixPrefs.moreDetails || !f.path.isLinuxPath) return
        val kind = kind(f)
        if (kind == 0) return
        val k = key(f)
        pool.execute {
            val t = synchronized(cache) { cache[k] } ?: runCatching { read(File(f.path.toString()), kind) }.getOrDefault("").also { synchronized(cache) { cache[k] = it } }
            if (t.isNotEmpty()) main.post { done(t) }
        }
    }

    private fun read(f: File, kind: Int): String = when (kind) {
        1 -> BitmapFactory.Options().run {
            inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.path, this)
            if (outWidth > 0) "$outWidth × $outHeight" else ""
        }
        4 -> f.inputStream().use { i ->
            val b = ByteArray(600)
            val n = i.read(b).coerceAtLeast(0)
            String(b, 0, n).lineSequence().map { it.trim() }.firstOrNull { it.length > 1 }?.take(90)?.let { "✦ $it" }.orEmpty()
        }
        else -> {
            val m = MediaMetadataRetriever()
            try {
                m.setDataSource(f.path)
                fun get(k: Int) = m.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
                val time = get(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { MixFormat.clock(it) }
                if (kind == 2) {
                    val w = get(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val h = get(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    val turned = get(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).let { it == "90" || it == "270" }
                    listOfNotNull(time, if (w != null && h != null) (if (turned) "$h × $w" else "$w × $h") else null).joinToString(" | ")
                } else {
                    val second = listOfNotNull(time, get(MediaMetadataRetriever.METADATA_KEY_ALBUM)).joinToString(" | ")
                    listOfNotNull(get(MediaMetadataRetriever.METADATA_KEY_ARTIST), second.ifEmpty { null }).joinToString("\n")
                }
            } finally {
                runCatching { m.release() }
            }
        }
    }
}
