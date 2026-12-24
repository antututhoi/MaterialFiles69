package me.zhanghai.android.files.mix69

import android.content.Context
import android.os.AsyncTask
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import java8.nio.file.Paths
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.util.CloseableLiveData
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success

/** The categories of MiXplorer's Home page, read from the phone's own media list. */
object MixCategory {
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val DOCUMENT = "document"
    const val ARCHIVE = "archive"
    const val APK = "apk"
    const val ALL = "all"
    const val RECENT = "recent"
    const val APP = "app"

    /** A search text that starts with this is a category, not words. */
    const val PREFIX = "\u0001cat:"

    val ids = listOf(APP, AUDIO, DOCUMENT, IMAGE, RECENT, VIDEO, ARCHIVE, APK, ALL)

    val extensions: Map<String, List<String>> = mapOf(
        IMAGE to listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg", "dng", "tif", "tiff"),
        VIDEO to listOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "flv", "ts", "wmv", "mpg", "mpeg", "m2ts", "vob"),
        AUDIO to listOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "amr", "mid"),
        DOCUMENT to listOf(
            "pdf", "txt", "md", "doc", "docx", "odt", "rtf", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "epub", "mobi", "azw3", "fb2", "cbz",
            "cbr", "djvu", "html", "htm", "json", "xml", "log",
        ),
        ARCHIVE to listOf("zip", "rar", "7z", "tar", "gz", "tgz", "xz", "bz2", "zst", "jar", "iso", "cab", "lz4"),
        APK to listOf("apk", "apks", "xapk", "apkm", "aab"),
    )

    fun title(id: String) = when (id) {
        IMAGE -> "Image"
        VIDEO -> "Video"
        AUDIO -> "Audio"
        DOCUMENT -> "Document"
        ARCHIVE -> "Archive"
        APK -> "APK"
        ALL -> "All Files"
        RECENT -> "Recent"
        APP -> "App"
        else -> id
    }

    @DrawableRes
    fun icon(id: String) = when (id) {
        IMAGE -> R.drawable.mix_ic_image
        VIDEO -> R.drawable.mix_ic_play_arrow
        AUDIO -> R.drawable.mix_ic_music_note
        DOCUMENT -> R.drawable.mix_ic_notes_doc
        ARCHIVE -> R.drawable.mix_ic_inventory_2
        APK -> R.drawable.mix_ic_android
        ALL -> R.drawable.mix_ic_insert_drive_file
        RECENT -> R.drawable.mix_ic_update
        APP -> R.drawable.mix_ic_apps
        else -> R.drawable.mix_ic_folder
    }

    /** Colour of the square behind the icon in the skins with coloured tiles. */
    fun tile(id: String): Int = when (id) {
        IMAGE -> 0xFF16B8B0.toInt()
        VIDEO -> 0xFFE25353.toInt()
        AUDIO -> 0xFFF9A62B.toInt()
        DOCUMENT -> 0xFFAD9C7A.toInt()
        ARCHIVE -> 0xFF5BA7E8.toInt()
        APK -> 0xFF4256A8.toInt()
        ALL -> 0xFF6C86A8.toInt()
        RECENT -> 0xFF4FA844.toInt()
        APP -> 0xFF5560BE.toInt()
        else -> 0xFF0E9F9A.toInt()
    }

    private val filesUri get() = MediaStore.Files.getContentUri("external")

    private fun where(id: String): String? {
        val type = MediaStore.Files.FileColumns.MEDIA_TYPE
        val data = MediaStore.MediaColumns.DATA
        fun byName(k: String) = extensions.getValue(k).joinToString(" OR ", "(", ")") { "$data LIKE '%.$it'" }
        return when (id) {
            IMAGE -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"
            VIDEO -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}"
            AUDIO -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}"
            DOCUMENT, ARCHIVE, APK -> byName(id)
            else -> null
        }
    }

    /** file paths of a category, newest first */
    private fun paths(context: Context, id: String, limit: Int): List<String> {
        val out = ArrayList<String>()
        val data = MediaStore.MediaColumns.DATA
        context.contentResolver.query(
            filesUri, arrayOf(data), where(id), null, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val p = c.getString(0) ?: continue
                if (id == RECENT && (p.contains("/.") || p.contains("/Android/"))) continue
                out.add(p)
            }
        }
        return out
    }

    class Stat(val count: Int, val size: Long)

    private val stats = ConcurrentHashMap<String, Stat>()
    fun cachedStat(id: String): Stat? = stats[id]

    /** How many files and how big all together (for the Home page). Runs in the background. */
    fun stat(context: Context, id: String): Stat? = runCatching {
        var n = 0
        var size = 0L
        if (id == RECENT) {
            for (p in paths(context, RECENT, 300)) {
                val f = java.io.File(p)
                if (f.isFile) {
                    n++
                    size += f.length()
                }
            }
        } else {
            context.contentResolver.query(
                filesUri, arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.MIME_TYPE), where(id), null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    if (id == ALL && c.isNull(1)) continue
                    n++
                    size += c.getLong(0)
                }
            }
        }
        Stat(n, size).also { stats[id] = it }
    }.getOrNull()

    /** Loads the files of a category; [part] gets what is there so far. */
    fun load(id: String, part: (List<FileItem>) -> Unit): List<FileItem> {
        val list = ArrayList<FileItem>()
        var last = System.currentTimeMillis()
        val limit = when (id) {
            RECENT -> 400
            ALL -> 6000
            else -> 20000
        }
        for (p in paths(application, id, limit)) {
            if (Thread.interrupted()) throw InterruptedException()
            val item = runCatching { Paths.get(p).loadFileItem() }.getOrNull() ?: continue
            if (item.attributes.isDirectory) continue
            list.add(item)
            if (id == RECENT && list.size >= 300) break
            if (System.currentTimeMillis() - last > 500) {
                part(ArrayList(list))
                last = System.currentTimeMillis()
            }
        }
        return list
    }
}

/** The files of a category as a list for the file screen. */
class MixCategoryLiveData(private val id: String) : CloseableLiveData<Stateful<List<FileItem>>>() {
    private var future: Future<Unit>? = null

    init {
        loadValue()
    }

    fun loadValue() {
        future?.cancel(true)
        value = Loading(value?.value)
        future = (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit<Unit> {
            try {
                postValue(Success(MixCategory.load(id) { postValue(Loading(it)) }))
            } catch (e: InterruptedException) {
                // closed
            } catch (e: Exception) {
                postValue(Failure(null, e))
            }
        }
    }

    override fun close() {
        future?.cancel(true)
    }
}
