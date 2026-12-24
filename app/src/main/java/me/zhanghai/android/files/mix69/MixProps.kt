package me.zhanghai.android.files.mix69

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.media.MediaMetadataRetriever
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.exifinterface.media.ExifInterface
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.util.Calendar
import java.util.zip.CRC32
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.file.isMedia
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.filelist.getMimeTypeName
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.provider.common.PosixFileAttributes
import me.zhanghai.android.files.provider.common.toInt
import me.zhanghai.android.files.provider.linux.isLinuxPath
import org.json.JSONObject

/** "Properties", "Checksum" and "Metadata" windows. */
object MixProps {
    /** Two columns: grey names at the left, values at the right; what can be tapped has the main colour. */
    private class Table(val c: Context) {
        val view = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        fun row(name: String, value: String, tap: (() -> Unit)? = null): TextView {
            val t = c.mixText(value, 13f, mc(if (tap != null) C.ACCENT else C.DIM), tap != null, 0).apply {
                ellipsize = null
                if (tap == null) setTextIsSelectable(true) else setOnClickListener { tap() }
            }
            view.addView(LinearLayout(c).apply {
                setPadding(0, c.dp(3), 0, c.dp(3))
                addView(c.mixText("$name:", 13f, mc(C.POPUP_TEXT), true).apply { gravity = Gravity.END; ellipsize = TextUtils.TruncateAt.END }, lp(c.dp(92), WRAP))
                addView(t, lp(0, WRAP, 1f).apply { marginStart = c.dp(9) })
            }, lp(MATCH, WRAP))
            return t
        }
    }

    fun show(s: MixFragment, path: Path) = MixStat.load({ path.loadFileItem() }) { f -> if (f == null) s.say("This can't be read") else one(s, f) }

    private fun comments() = runCatching { JSONObject(MixPrefs.str("comments", "{}")) }.getOrElse { JSONObject() }

    private fun one(s: MixFragment, f: FileItem) {
        val c = s.ctx
        val p = f.path
        val dir = f.attributes.isDirectory
        MixDialog(c, MixStorage.rootName(p) ?: f.name, MixIcons.of(c, f)).apply {
            val t = Table(c)
            val shownPath = p.toUserFriendlyString()
            t.row("Path", shownPath) { MixWindows.copyText(c, shownPath, "Path copied") }
            val uri = p.fileProviderUri.toString()
            t.row("Content URI", uri) { MixWindows.copyText(c, uri, "Address copied") }.apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.MIDDLE
            }
            f.symbolicLinkTarget?.let { t.row("Link to", it) }
            var stat: MixStat? = null
            if (dir) {
                val size = t.row("Size", "…")
                stat = MixStat.count(listOf(p), inner = true) { x, end ->
                    size.text = "${MixFormat.size(x.size)}${if (x.size >= 1024) "  (${"%,d".format(x.size)} B)" else ""}\n${MixFormat.count(x.folders, x.files)}" + if (end) "" else " …"
                }
            } else {
                val n = f.attributes.size()
                t.row("Size", MixFormat.size(n) + if (n >= 1024) "  (${"%,d".format(n)} B)" else "")
            }
            if (p.isLinuxPath) runCatching { android.system.Os.stat(p.toString()) }.getOrNull()?.let { st -> if (!dir) t.row("Used", MixFormat.size(st.st_blocks * 512)) }
            val space = if (MixStorage.rootName(p) != null) MixStorage.space(p) else null
            space?.let { t.row("Storage", "${MixFormat.size(it.used)} of ${MixFormat.size(it.total)} used\n${MixFormat.size(it.free)} free") }
            val time = f.attributes.lastModifiedTime().toMillis()
            lateinit var modified: TextView
            modified = t.row("Modified", stamp(time)) { pickTime(c, p, time) { modified.text = stamp(it); s.pane?.reload() } }
            if (p.isLinuxPath) runCatching { android.system.Os.lstat(p.toString()) }.getOrNull()?.let { st ->
                t.row("Changed", MixFormat.dateLong(st.st_ctime * 1000))
                t.row("Accessed", MixFormat.dateLong(st.st_atime * 1000))
            }
            t.row("Type", if (dir) "Folder" else f.getMimeTypeName(c) + "\n" + f.mimeType.value)
            t.row("Hidden", if (f.isHidden) "Yes" else "No")
            val attr = f.attributes as? PosixFileAttributes
            val mode = attr?.mode()?.toInt()
            if (mode != null) {
                val text = buildString { for (i in 8 downTo 0) append(if (mode shr i and 1 == 1) "rwxrwxrwx"[8 - i] else '-') } + "  (%03o)".format(mode and 0xFFF)
                if (p.isLinuxPath) t.row("Permissions", text) { MixWindows.permissions(c, p) { } } else t.row("Permissions", text)
                val who = listOfNotNull(attr.owner()?.name, attr.group()?.name).joinToString(" : ")
                if (who.isNotEmpty()) t.row("Owner", who)
            } else if (p.fileSystem.isReadOnly) t.row("Permissions", "read only")
            if (p.isLinuxPath && dir) MixMounts.of(p.toString())?.let { t.row("Device", "${it.device}\n${it.point}  (${it.type})") }
            if (!dir) {
                t.row("Checksum", "Calculate") { checksum(c, p) }
                if (f.mimeType.isImage || f.mimeType.isMedia || f.mimeType.isApk) {
                    val m = t.row("Metadata", "…") { metadata(c, f) }
                    MixStat.load({ details(c, f) }) { l -> m.text = if (l.isNullOrEmpty()) "None" else l.take(4).joinToString("\n") { "${it.first}: ${it.second}" } + if (l.size > 4) "\nMore…" else "" }
                }
            }
            add(t.view, top = 2f)
            val key = MixPlace.of(p)
            val comment = MixField(c, "Comment", comments().optString(key), multi = true)
            add(comment, top = 8f)
            dialog.setOnDismissListener {
                stat?.stop()
                val j = comments()
                val text = comment.value.trim()
                if (text != j.optString(key)) {
                    if (text.isEmpty()) j.remove(key) else j.put(key, text)
                    MixPrefs.putStr("comments", j.toString())
                }
            }
            show()
        }
    }

    private fun stamp(ms: Long) = MixFormat.dateLong(ms) + MixFormat.ago(ms).let { if (it.isEmpty()) "" else "\n$it" }

    /** Date, then time; writes it to the file. */
    private fun pickTime(c: Context, p: Path, now: Long, done: (Long) -> Unit) {
        val k = Calendar.getInstance().apply { timeInMillis = now }
        DatePickerDialog(c, { _, y, m, d ->
            TimePickerDialog(c, { _, h, min ->
                k.set(y, m, d, h, min, 0)
                MixStat.load({ Files.setLastModifiedTime(p, FileTime.fromMillis(k.timeInMillis)) }) { r ->
                    if (r == null) c.say("This storage doesn't allow another date") else done(k.timeInMillis)
                }
            }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), true).show()
        }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun many(s: MixFragment, files: List<FileItem>) {
        val c = s.ctx
        MixDialog(c, MixFormat.items(files.size)).apply {
            val t = Table(c)
            files[0].path.parent?.let { t.row("Folder", it.toUserFriendlyString()) }
            val size = t.row("Size", "…")
            val stat = MixStat.count(files.map { it.path }) { x, end ->
                size.text = "${MixFormat.size(x.size)}${if (x.size >= 1024) "  (${"%,d".format(x.size)} B)" else ""}\n${MixFormat.count(x.folders, x.files)}" + if (end) "" else " …"
            }
            val times = files.map { it.attributes.lastModifiedTime().toMillis() }
            t.row("Oldest", MixFormat.dateLong(times.min()))
            t.row("Newest", MixFormat.dateLong(times.max()))
            val kinds = files.groupingBy { if (it.attributes.isDirectory) "Folder" else it.name.substringAfterLast('.', "no ending").uppercase() }.eachCount().entries.sortedByDescending { it.value }
            t.row("Types", kinds.take(12).joinToString("\n") { "${it.key}: ${it.value}" })
            add(t.view)
            dialog.setOnDismissListener { stat.stop() }
            button("OK")
            show()
        }
    }

    // ------------------------------------------------------------------ checksum

    fun checksum(c: Context, p: Path) {
        val names = listOf("CRC32", "MD5", "SHA-1", "SHA-256", "SHA-384", "SHA-512")
        MixDialog(c, "Checksum", wide = true).apply {
            text(p.name, mc(C.DIM), 12f, top = 0f)
            val rows = names.map { n ->
                text(n.replace("-", ""), bold = true, size = 12f, top = 7f)
                val v = text("…", mc(C.ACCENT), 12f, top = 1f)
                v.setOnClickListener { MixWindows.copyText(c, v.text.toString(), "$n copied") }
                v
            }
            val compare = MixField(c, "Compare with", "", hint = "Paste a checksum")
            add(compare, top = 10f)
            val answer = text("", bold = true)
            fun check() {
                val want = compare.value.trim().lowercase().replace(Regex("[^0-9a-f]"), "")
                if (want.isEmpty()) {
                    answer.text = ""
                    return
                }
                val hit = names.indices.firstOrNull { rows[it].text.toString() == want }
                answer.text = if (hit != null) "✓ The same (${names[hit]})" else "✗ Different"
            }
            compare.edit.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun onTextChanged(t: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun afterTextChanged(t: android.text.Editable?) = check()
            })
            var stop = false
            dialog.setOnDismissListener { stop = true }
            button("OK")
            show()
            MixStat.load({
                val crc = CRC32()
                val sums = names.drop(1).map { MessageDigest.getInstance(it) }
                val total = Files.size(p).coerceAtLeast(1)
                var done = 0L
                var last = 0L
                Files.newInputStream(p).use { i ->
                    val buf = ByteArray(1 shl 18)
                    while (!stop) {
                        val n = i.read(buf)
                        if (n < 0) break
                        crc.update(buf, 0, n)
                        sums.forEach { it.update(buf, 0, n) }
                        done += n
                        if (System.currentTimeMillis() - last > 300) {
                            last = System.currentTimeMillis()
                            val pct = done * 100 / total
                            MixStat.ui { rows[0].text = "$pct%" }
                        }
                    }
                }
                listOf("%08x".format(crc.value)) + sums.map { m -> m.digest().joinToString("") { "%02x".format(it) } }
            }) { l ->
                if (l == null) rows.forEach { it.text = "?" } else l.forEachIndexed { i, v -> rows[i].text = v }
                check()
            }
        }
    }

    // ------------------------------------------------------------------ metadata

    fun metadata(c: Context, f: FileItem) {
        MixDialog(c, "Metadata", wide = true).apply {
            text(f.name, mc(C.DIM), 12f, top = 0f)
            val t = Table(c)
            add(t.view)
            button("Copy", keep = true) {
                MixStat.load({ details(c, f) }) { l -> MixWindows.copyText(c, l.orEmpty().joinToString("\n") { "${it.first}: ${it.second}" }) }
            }
            button("OK")
            show()
            MixStat.load({ details(c, f) }) { l -> if (l.isNullOrEmpty()) t.row("Metadata", "None") else l.forEach { t.row(it.first, it.second) } }
        }
    }

    private fun details(c: Context, f: FileItem): List<Pair<String, String>> = when {
        f.mimeType.isApk && f.path.isLinuxPath -> MixApk.info(c, f.path.toString(), android.content.pm.PackageManager.GET_PERMISSIONS)?.let { p ->
            listOf("Name" to (p.applicationInfo?.loadLabel(c.packageManager)?.toString() ?: "?"), "Package" to p.packageName, "Version" to p.versionName.orEmpty()) +
                p.requestedPermissions.orEmpty().map { "Permission" to it.substringAfterLast('.') }
        }.orEmpty()
        f.mimeType.isImage -> image(f)
        f.mimeType.isMedia -> media(c, f)
        else -> emptyList()
    }

    private fun image(f: FileItem): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        Files.newInputStream(f.path).use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth > 0) out += "Size" to "${o.outWidth} x ${o.outHeight}  (%.1f MP)".format(o.outWidth.toLong() * o.outHeight / 1e6)
        val e = runCatching { Files.newInputStream(f.path).use { ExifInterface(it) } }.getOrNull() ?: return out
        val tags = listOf(
            "Taken" to ExifInterface.TAG_DATETIME_ORIGINAL, "Maker" to ExifInterface.TAG_MAKE, "Camera" to ExifInterface.TAG_MODEL, "Lens" to ExifInterface.TAG_LENS_MODEL,
            "Exposure" to ExifInterface.TAG_EXPOSURE_TIME, "Aperture" to ExifInterface.TAG_F_NUMBER, "ISO" to ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            "Focal length" to ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "Flash" to ExifInterface.TAG_FLASH, "Turned" to ExifInterface.TAG_ORIENTATION,
            "Software" to ExifInterface.TAG_SOFTWARE, "Artist" to ExifInterface.TAG_ARTIST, "Copyright" to ExifInterface.TAG_COPYRIGHT,
            "Description" to ExifInterface.TAG_IMAGE_DESCRIPTION, "Comment" to ExifInterface.TAG_USER_COMMENT,
        )
        for ((n, t) in tags) e.getAttribute(t)?.trim()?.takeIf { it.isNotEmpty() && it != "0" }?.let { v ->
            out += n to if (t == ExifInterface.TAG_EXPOSURE_TIME) v.toDoubleOrNull()?.let { x -> if (x in 0.0001..0.9) "1/${(1 / x).toInt()} s" else "$x s" } ?: v else v
        }
        e.latLong?.let { out += "Place" to "%.6f, %.6f".format(it[0], it[1]) }
        return out
    }

    private fun media(c: Context, f: FileItem): List<Pair<String, String>> {
        val m = MediaMetadataRetriever()
        try {
            if (f.path.isLinuxPath) m.setDataSource(f.path.toString()) else m.setDataSource(c, f.path.fileProviderUri)
            val out = ArrayList<Pair<String, String>>()
            fun get(n: String, k: Int, w: (String) -> String? = { it }) = m.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }?.let(w)?.let { out += n to it }
            get("Title", MediaMetadataRetriever.METADATA_KEY_TITLE)
            get("Artist", MediaMetadataRetriever.METADATA_KEY_ARTIST)
            get("Album", MediaMetadataRetriever.METADATA_KEY_ALBUM)
            get("Album artist", MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            get("Track", MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            get("Genre", MediaMetadataRetriever.METADATA_KEY_GENRE)
            get("Year", MediaMetadataRetriever.METADATA_KEY_YEAR)
            get("Length", MediaMetadataRetriever.METADATA_KEY_DURATION) { MixFormat.clock(it.toLongOrNull() ?: 0) }
            val w = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (w != null && h != null) out += "Size" to "$w x $h"
            get("Frames/s", MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
            get("Turned", MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) { if (it == "0") null else "$it°" }
            get("Bitrate", MediaMetadataRetriever.METADATA_KEY_BITRATE) { "${(it.toLongOrNull() ?: 0) / 1000} kb/s" }
            get("Type", MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            get("Date", MediaMetadataRetriever.METADATA_KEY_DATE)
            get("Place", MediaMetadataRetriever.METADATA_KEY_LOCATION)
            // tracks: codecs, languages
            runCatching {
                val x = android.media.MediaExtractor()
                if (f.path.isLinuxPath) x.setDataSource(f.path.toString()) else x.setDataSource(c, f.path.fileProviderUri, null)
                for (i in 0 until x.trackCount) {
                    val t = x.getTrackFormat(i)
                    fun n(k: String) = if (t.containsKey(k)) runCatching { t.getInteger(k).toString() }.getOrNull() else null
                    val mime = t.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                    val more = listOfNotNull(
                        n(android.media.MediaFormat.KEY_FRAME_RATE)?.let { "$it fps" }, n(android.media.MediaFormat.KEY_SAMPLE_RATE)?.let { "$it Hz" },
                        n(android.media.MediaFormat.KEY_CHANNEL_COUNT)?.let { "$it ch" }, t.getString(android.media.MediaFormat.KEY_LANGUAGE)?.takeIf { it != "und" },
                    ).joinToString(", ")
                    out += "Track ${i + 1}" to "$mime  $more"
                }
                x.release()
            }
            return out
        } finally {
            runCatching { m.release() }
        }
    }

    @Suppress("unused")
    private val keep = View::class
}
