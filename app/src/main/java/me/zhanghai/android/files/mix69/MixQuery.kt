package me.zhanghai.android.files.mix69

import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.attribute.BasicFileAttributes
import java.util.regex.Pattern
import me.zhanghai.android.files.provider.linux.isLinuxPath
import org.json.JSONObject

/** How a typed word is compared with a name. */
object MixMatch {
    val modes = listOf("Contains", "Prefix", "Suffix", "Words", "Regex")

    fun of(text: String, mode: Int): (String) -> Boolean {
        val t = text.trim()
        if (t.isEmpty()) return { true }
        return when (mode) {
            1 -> { n -> n.startsWith(t, true) }
            2 -> { n -> n.endsWith(t, true) || n.substringBeforeLast('.').endsWith(t, true) }
            3 -> {
                val words = t.split(Regex("\\s+"))
                val f: (String) -> Boolean = { n -> words.all { n.contains(it, true) } }
                f
            }
            4 -> {
                val p = runCatching { Pattern.compile(t, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE) }.getOrNull()
                if (p == null) { _ -> false } else { n -> p.matcher(n).find() }
            }
            else -> { n -> n.contains(t, true) }
        }
    }
}

/** Everything that can be set in the "Search recursively" window. Travels as text inside the normal search. */
data class MixQuery(
    val text: String = "",
    val mode: Int = 0,
    /** all, folder, file, image, audio, video, document, archive, apk */
    val type: String = "all",
    val currentOnly: Boolean = false,
    val content: Boolean = false,
    val insideArchive: Boolean = false,
    val ignoreNoSearch: Boolean = false,
    val hidden: Boolean = true,
    val larger: Long = 0,
    val smaller: Long = 0,
    val before: Long = 0,
    val after: Long = 0,
) {
    override fun toString(): String = PREFIX + JSONObject().put("t", text).put("m", mode).put("k", type).put("c", currentOnly).put("f", content)
        .put("a", insideArchive).put("i", ignoreNoSearch).put("h", hidden).put("l", larger).put("s", smaller).put("b", before).put("d", after)

    private val name: (String) -> Boolean = MixMatch.of(text, mode)

    fun matches(path: Path, attributes: BasicFileAttributes?): Boolean {
        val n = path.fileName?.toString() ?: return false
        if (!hidden && n.startsWith(".")) return false
        val dir = attributes?.isDirectory ?: false
        when (type) {
            "all" -> {}
            "folder" -> if (!dir) return false
            "file" -> if (dir) return false
            else -> {
                if (dir) return false
                val e = n.substringAfterLast('.', "").lowercase()
                if (e !in MixCategory.extensions[type].orEmpty()) return false
            }
        }
        val size = attributes?.size() ?: 0L
        if (larger > 0 && (dir || size <= larger)) return false
        if (smaller > 0 && (dir || size >= smaller)) return false
        val time = attributes?.lastModifiedTime()?.toMillis() ?: 0L
        if (before > 0 && time >= before) return false
        if (after > 0 && time <= after) return false
        if (name(n)) return true
        return content && !dir && text.isNotBlank() && size in 1..MAX_TEXT && inContent(path)
    }

    /** Looks for the word inside a (text) file. */
    private fun inContent(path: Path): Boolean = runCatching {
        val ext = path.fileName.toString().substringAfterLast('.', "").lowercase()
        if (ext in BINARY) return false
        Files.newInputStream(path).use { s ->
            val head = ByteArray(1024)
            val n = s.read(head)
            if (n <= 0 || (0 until n).any { head[it] == 0.toByte() }) return false
            val rest = s.readBytes()
            name(String(head, 0, n, Charsets.UTF_8) + String(rest, Charsets.UTF_8))
        }
    }.getOrDefault(false)

    /** A folder with a ".nosearch" file is left out. */
    fun skipFolder(path: Path): Boolean =
        !ignoreNoSearch && path.isLinuxPath && java.io.File(path.toString(), ".nosearch").exists()

    companion object {
        const val PREFIX = "\u0001q:"
        private const val MAX_TEXT = 8L * 1024 * 1024
        private val BINARY = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "mp4", "mkv", "webm", "avi", "mov", "mp3", "m4a", "ogg", "flac", "opus", "zip", "rar", "7z", "apk", "gz",
            "xz", "so", "ttf", "otf", "pdf", "db",
        )

        fun parse(s: String): MixQuery? {
            if (!s.startsWith(PREFIX)) return null
            return runCatching {
                val o = JSONObject(s.removePrefix(PREFIX))
                MixQuery(
                    o.optString("t"), o.optInt("m"), o.optString("k", "all"), o.optBoolean("c"), o.optBoolean("f"), o.optBoolean("a"),
                    o.optBoolean("i"), o.optBoolean("h", true), o.optLong("l"), o.optLong("s"), o.optLong("b"), o.optLong("d"),
                )
            }.getOrNull()
        }

        /** What the title shows while results are on screen. */
        fun label(s: String): String {
            val q = parse(s) ?: return s
            return q.text.ifEmpty { if (q.type == "all") "Search" else MixCategory.title(q.type) }
        }
    }
}
