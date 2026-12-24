package me.zhanghai.android.files.mix69

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.file.icon
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.viewer.image.ImageViewerActivity
import me.zhanghai.android.files.viewer.text.TextEditorActivity

/** The viewers inside this app; they are the first lines of the "Open with" window. */
object MixViewer {
    class Entry(val id: String, val title: String, @DrawableRes val icon: Int, val open: (Context, FileItem) -> Unit)

    private fun part(id: String) = MixPrefs.sp.getBoolean("mix69_part_$id", true)

    /** Settings > Components: every viewer can be switched off. */
    val parts = listOf(
        "image" to "Image Viewer", "text" to "Text Editor", "web" to "HTML / Markdown Viewer", "db" to "SQLite Viewer", "font" to "Font Viewer",
        "hex" to "Hex Viewer", "audio" to "Music Player",
    )

    private fun start(context: Context, f: FileItem, mime: MimeType, type: Class<*>, extras: (Intent) -> Intent) =
        MixWindows.view(context, f.path, mime, extras, ComponentName(context, type))

    private val texts = setOf(
        "txt", "md", "log", "json", "xml", "csv", "srt", "ass", "vtt", "ini", "conf", "cfg", "prop", "properties", "yml", "yaml", "toml", "sh", "bat", "ps1", "py", "kt", "java",
        "js", "ts", "css", "html", "htm", "c", "h", "cpp", "gradle", "sql", "smali", "nfo", "lrc", "m3u", "m3u8", "gitignore",
    )

    fun forFile(f: FileItem, extras: (Intent) -> Intent): List<Entry> {
        val ext = f.name.substringAfterLast('.', "").lowercase()
        val out = ArrayList<Entry>()
        val icon = f.mimeType.icon
        if (f.mimeType.isImage) out += image(f, extras)
        if (ext in setOf("html", "htm", "mht", "md", "svg")) out += web(f)
        if (ext in setOf("db", "sqlite", "sqlite3", "db3")) out += db(f)
        if (ext in setOf("ttf", "otf", "ttc")) out += font(f)
        if (icon == MimeTypeIcon.AUDIO) out += audio(f)
        if (ext in texts || icon == MimeTypeIcon.TEXT || icon == MimeTypeIcon.CODE) out += text(f, extras)
        out += hex(f)
        return out.filter { part(it.id) }
    }

    fun forType(mime: String, f: FileItem, extras: (Intent) -> Intent): List<Entry> = when {
        mime.startsWith("text/") -> listOf(text(f, extras), web(f), hex(f))
        mime.startsWith("image/") -> listOf(image(f, extras))
        mime.startsWith("audio/") -> listOf(audio(f))
        mime == "*/*" -> listOf(text(f, extras), db(f), font(f), hex(f))
        else -> emptyList()
    }.filter { part(it.id) }

    private fun image(f: FileItem, extras: (Intent) -> Intent) =
        Entry("image", "Image Viewer", R.drawable.mix_ic_image) { c, x -> start(c, x, x.mimeType, ImageViewerActivity::class.java, extras) }

    private fun text(f: FileItem, extras: (Intent) -> Intent) =
        Entry("text", "Text Editor", R.drawable.mix_ic_notes_doc) { c, x -> start(c, x, x.mimeType, TextEditorActivity::class.java, extras) }

    private fun web(f: FileItem) = Entry("web", "HTML / Markdown Viewer", R.drawable.mix_ic_code) { c, x -> MixViewActivity.open(c, x.path, MixViewActivity.WEB) }
    private fun db(f: FileItem) = Entry("db", "SQLite Viewer", R.drawable.mix_ic_storage) { c, x -> MixViewActivity.open(c, x.path, MixViewActivity.DB) }
    private fun font(f: FileItem) = Entry("font", "Font Viewer", R.drawable.mix_ic_text_format) { c, x -> MixViewActivity.open(c, x.path, MixViewActivity.FONT) }
    private fun hex(f: FileItem) = Entry("hex", "Hex Viewer", R.drawable.mix_ic_tag) { c, x -> MixViewActivity.open(c, x.path, MixViewActivity.HEX) }
    private fun audio(f: FileItem) = Entry("audio", "Music Player", R.drawable.mix_ic_music_note) { c, x -> MixViewActivity.open(c, x.path, MixViewActivity.AUDIO) }
}
