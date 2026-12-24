package me.zhanghai.android.files.mix69

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Typeface
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.StandardCopyOption
import java.io.File
import java.io.RandomAccessFile
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.util.extraPath

/** The small viewers: hex, web page / Markdown, SQLite, font and music. */
class MixViewActivity : MixActivity() {
    private var end: () -> Unit = {}
    private lateinit var path: Path

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = intent.extraPath
        if (p == null) {
            finish()
            return
        }
        path = p
        title(p.name)
        val kind = intent.getStringExtra(KIND)
        // everything here needs a real file; files from servers are fetched first
        MixStat.load({
            if (p.isLinuxPath) File(p.toString()) else {
                val t = File(File(cacheDir, "mix_view").apply { mkdirs() }, p.name)
                Files.copy(p, java8.nio.file.Paths.get(t.path), StandardCopyOption.REPLACE_EXISTING)
                t
            }
        }) { f ->
            if (isDestroyed) return@load
            if (f == null || !f.canRead()) {
                message("This file can't be read")
                return@load
            }
            runCatching {
                when (kind) {
                    HEX -> hex(f)
                    WEB -> web(f)
                    DB -> db(f)
                    FONT -> font(f)
                    AUDIO -> audio(f)
                }
            }.onFailure { message(it.message ?: "It could not be shown") }
        }
    }

    override fun onDestroy() {
        end()
        super.onDestroy()
    }

    private fun message(t: String) {
        content.removeAllViews()
        content.addView(mixText(t, 14f, mc(C.DIM), true, 8).apply { gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(24), 0) }, ViewGroup.LayoutParams(MATCH, MATCH))
    }

    // ------------------------------------------------------------------ hex

    private fun hex(f: File) {
        val r = RandomAccessFile(f, "r")
        end = { runCatching { r.close() } }
        val size = r.length()
        val per = if (resources.configuration.screenWidthDp > 560) 16 else 8
        val list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        class H(val t: TextView) : RecyclerView.ViewHolder(t)
        list.adapter = object : RecyclerView.Adapter<H>() {
            override fun getItemCount() = ((size + per - 1) / per).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            override fun onCreateViewHolder(parent: ViewGroup, type: Int) = H(mixText("", 11.5f, mc(C.TEXT)).apply {
                typeface = Typeface.MONOSPACE
                layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
                setPadding(0, dp(1), 0, dp(1))
            })

            override fun onBindViewHolder(h: H, i: Int) {
                val at = i.toLong() * per
                val b = ByteArray(per)
                r.seek(at)
                val n = r.read(b).coerceAtLeast(0)
                val s = android.text.SpannableStringBuilder("%08X  ".format(at))
                s.setSpan(android.text.style.ForegroundColorSpan(mc(C.ACCENT)), 0, s.length, 0)
                for (k in 0 until per) s.append(if (k < n) "%02X ".format(b[k]) else "   ")
                s.append(' ')
                val a = s.length
                for (k in 0 until n) s.append(b[k].toInt().toChar().let { if (it in ' '..'~') it else '·' })
                s.setSpan(android.text.style.ForegroundColorSpan(mc(C.DIM)), a, s.length, 0)
                h.t.text = s
            }
        }
        title(path.name, MixFormat.size(size))
        button(R.drawable.mix_ic_search, "Find") {
            askText("Find", "Text, or bytes like 0x50 4B 03", MixPrefs.str("hex_find"), "Find") { t ->
                MixPrefs.putStr("hex_find", t)
                val what = if (t.startsWith("0x")) t.drop(2).replace(" ", "").chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray() else t.toByteArray()
                if (what.isEmpty()) return@askText
                val from = ((list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition() + 1L) * per
                MixStat.load({ RandomAccessFile(f, "r").use { x -> find(x, what, from) } }) { at ->
                    if (at == null || at < 0) say("Not found below this place") else {
                        (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset((at / per).toInt(), 0)
                        say("At %X".format(at))
                    }
                }
            }
        }
        button(R.drawable.mix_ic_arrow_downward, "Go to") {
            askText("Go to", "Address (hex)", "0", "Go") { t -> t.trim().toLongOrNull(16)?.let { (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset((it / per).toInt(), 0) } }
        }
        content.addView(list)
    }

    private fun find(r: RandomAccessFile, what: ByteArray, from: Long): Long {
        val buf = ByteArray(1 shl 20)
        var pos = from
        r.seek(pos)
        var keep = 0
        while (true) {
            val n = r.read(buf, keep, buf.size - keep)
            if (n <= 0) return -1
            val all = keep + n
            var i = 0
            while (i <= all - what.size) {
                var k = 0
                while (k < what.size && buf[i + k] == what[k]) k++
                if (k == what.size) return pos - keep + i
                i++
            }
            pos += n
            keep = minOf(what.size - 1, all)
            System.arraycopy(buf, all - keep, buf, 0, keep)
        }
    }

    // ------------------------------------------------------------------ web page and Markdown

    @SuppressLint("SetJavaScriptEnabled")
    private fun web(f: File) {
        val w = WebView(this)
        w.settings.apply {
            allowFileAccess = true
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            // pages from files are shown, but their scripts stay off until they are wanted
            javaScriptEnabled = false
        }
        if (f.extension.lowercase() == "md") {
            w.setBackgroundColor(mc(C.BG))
            w.loadDataWithBaseURL("file://" + f.parent + "/", markdown(f.readText()), "text/html", "utf-8", null)
        } else {
            w.loadUrl(android.net.Uri.fromFile(f).toString())
        }
        button(R.drawable.mix_ic_search, "Find") { askText("Find", "Text", "", "Find") { w.findAllAsync(it) } }
        button(R.drawable.mix_ic_more_vert, "Menu") { v ->
            MixPopup.show(v, listOf(
                MixItem("Scripts", checked = w.settings.javaScriptEnabled) {
                    w.settings.javaScriptEnabled = !w.settings.javaScriptEnabled
                    w.reload()
                },
                MixItem("Next hit") { w.findNext(true) },
                MixItem("Print") { (getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager).print(path.name, w.createPrintDocumentAdapter(path.name), null) },
                MixItem("Open in the browser") { MixWindows.launch(this, Intent(Intent.ACTION_VIEW).setDataAndType(path.fileProviderUri, "text/html").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) },
            ))
        }
        end = { w.destroy() }
        content.addView(w, ViewGroup.LayoutParams(MATCH, MATCH))
    }

    private fun markdown(text: String): String {
        fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        fun inline(t: String) = esc(t).replace(Regex("`([^`]+)`"), "<code>$1</code>").replace(Regex("!\\[([^]]*)]\\(([^)\\s]+)[^)]*\\)"), "<img alt=\"$1\" src=\"$2\">")
            .replace(Regex("\\[([^]]+)]\\(([^)\\s]+)[^)]*\\)"), "<a href=\"$2\">$1</a>").replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>").replace(Regex("(?<![*\\w])\\*(?!\\s)(.+?)\\*"), "<i>$1</i>")
            .replace(Regex("~~(.+?)~~"), "<s>$1</s>")
        val out = StringBuilder()
        var list = ""
        var code = false
        var table = false
        fun close() {
            if (list.isNotEmpty()) out.append("</$list>")
            list = ""
            if (table) out.append("</table>")
            table = false
        }
        for (l in text.lines()) {
            val t = l.trim()
            if (t.startsWith("```")) {
                close()
                out.append(if (code) "</pre>" else "<pre>")
                code = !code
                continue
            }
            if (code) {
                out.append(esc(l)).append('\n')
                continue
            }
            val head = Regex("^(#{1,6})\\s+(.*)").find(t)
            when {
                head != null -> { close(); out.append("<h${head.groupValues[1].length}>${inline(head.groupValues[2].trimEnd('#', ' '))}</h${head.groupValues[1].length}>") }
                t.matches(Regex("(-{3,}|\\*{3,}|_{3,})")) -> { close(); out.append("<hr>") }
                t.startsWith(">") -> { close(); out.append("<blockquote>${inline(t.trimStart('>', ' '))}</blockquote>") }
                t.startsWith("|") -> {
                    if (!table) { close(); out.append("<table>"); table = true }
                    if (!t.matches(Regex("[|:\\-\\s]+"))) out.append("<tr>").append(t.trim('|').split('|').joinToString("") { "<td>${inline(it.trim())}</td>" }).append("</tr>")
                }
                t.matches(Regex("^[-*+]\\s+.*")) -> { if (list != "ul") { close(); out.append("<ul>"); list = "ul" }; out.append("<li>${inline(t.drop(2).trim())}</li>") }
                t.matches(Regex("^\\d+[.)]\\s+.*")) -> { if (list != "ol") { close(); out.append("<ol>"); list = "ol" }; out.append("<li>${inline(t.substringAfter(' ').trim())}</li>") }
                t.isEmpty() -> { close(); out.append("<p>") }
                else -> { if (list.isNotEmpty() || table) close(); out.append(inline(t)).append("<br>") }
            }
        }
        close()
        fun hex(c: C) = "#%06X".format(mc(c) and 0xFFFFFF)
        return "<meta name=viewport content='width=device-width'><style>body{background:${hex(C.BG)};color:${hex(C.TEXT)};font:15px/1.5 sans-serif;padding:8px 14px;word-wrap:break-word}a,h1,h2,h3{color:${hex(C.ACCENT)}}" +
            "img{max-width:100%}pre,code{background:${hex(C.SECTION)};font-family:monospace;white-space:pre-wrap}pre{padding:8px}blockquote{border-left:3px solid ${hex(C.ACCENT)};margin:4px 0;padding-left:10px}" +
            "table{border-collapse:collapse}td{border:1px solid ${hex(C.LINE)};padding:4px 8px}</style>$out"
    }

    // ------------------------------------------------------------------ SQLite

    private fun db(f: File) {
        val d = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY)
        end = { runCatching { d.close() } }
        val names = ArrayList<String>()
        d.rawQuery("SELECT name FROM sqlite_master WHERE type IN ('table','view') ORDER BY name", null).use { while (it.moveToNext()) names += it.getString(0) }
        if (names.isEmpty()) {
            message("There are no tables in this file")
            return
        }
        var sql = "SELECT * FROM \"${names[0]}\""
        var page = 0
        val step = 100
        fun show() {
            content.removeAllViews()
            val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            fun cell(t: String, head: Boolean, wide: Int) = mixText(t, 11.5f, mc(if (head) C.ACCENT else C.TEXT), head, 1).apply {
                setPadding(dp(8), dp(7), dp(8), dp(7))
                layoutParams = lp(wide, WRAP)
                if (!head) setOnClickListener { MixDialog(context, "Value").apply { text(t).setTextIsSelectable(true); button("Copy") { MixWindows.copyText(context, t) }; show() } }
            }
            d.rawQuery(sql + if (sql.contains("limit", true)) "" else " LIMIT $step OFFSET ${page * step}", null).use { c ->
                val n = c.columnCount
                val rows = ArrayList<List<String>>()
                while (c.moveToNext()) rows += (0 until n).map { i -> if (c.getType(i) == android.database.Cursor.FIELD_TYPE_BLOB) "[${MixFormat.size(c.getBlob(i).size.toLong())}]" else c.getString(i) ?: "NULL" }
                val wide = (0 until n).map { i -> dp((maxOf(c.columnNames[i].length, rows.maxOfOrNull { it[i].length } ?: 0).coerceIn(4, 32) * 7.4f + 18)) }
                table.addView(LinearLayout(this).apply { setBackgroundColor(mc(C.SECTION)); for (i in 0 until n) addView(cell(c.columnNames[i], true, wide[i])) })
                rows.forEachIndexed { k, r -> table.addView(LinearLayout(this).apply { if (k % 2 == 1) setBackgroundColor(mc(C.SECTION)); for (i in 0 until n) addView(cell(r[i], false, wide[i])) }) }
                title(path.name, "${if (sql.startsWith("SELECT * FROM")) sql.substringAfter("FROM ").trim('"') else "Query"}   ${page * step + 1} - ${page * step + rows.size}")
            }
            content.addView(ScrollView(this).apply { addView(HorizontalScrollView(context).apply { addView(table) }) })
        }
        fun safe(f: () -> Unit) = runCatching(f).onFailure { say(it.message ?: "This didn't work") }
        button(R.drawable.mix_ic_storage, "Tables") { v -> MixPopup.show(v, names.map { t -> MixItem(t) { sql = "SELECT * FROM \"$t\""; page = 0; safe { show() } } }) }
        button(R.drawable.mix_ic_terminal, "SQL") { askText("SQL", "Query (read only)", sql, "Run", multi = true) { q -> sql = q.trim().trimEnd(';'); page = 0; safe { show() } } }
        button(R.drawable.mix_ic_skip_previous, "Before") { if (page > 0) { page--; safe { show() } } }
        button(R.drawable.mix_ic_skip_next, "Next") { page++; safe { show() } }
        show()
    }

    // ------------------------------------------------------------------ font

    private fun font(f: File) {
        val face = Typeface.createFromFile(f)
        val all = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }
        var words = MixPrefs.str("font_text", "The quick brown fox jumps over the lazy dog")
        fun fill() {
            all.removeAllViews()
            for (s in listOf(34f, 24f, 18f, 14f, 11f)) {
                all.addView(mixText("${s.toInt()} sp", 10.5f, mc(C.DIM)), lp(WRAP, WRAP).apply { topMargin = dp(10) })
                all.addView(mixText(words, s, mc(C.TEXT), false, 0).apply { typeface = face; ellipsize = null })
            }
            for (t in listOf("ABCDEFGHIJKLMNOPQRSTUVWXYZ", "abcdefghijklmnopqrstuvwxyz", "0123456789 !?&@#%()[]{}<>*+-=/\\", "ĂÂĐÊÔƠƯ ăâđêôơư áàảãạ ếềểễệ")) {
                all.addView(mixText(t, 22f, mc(C.ACCENT), false, 0).apply { typeface = face; ellipsize = null }, lp(MATCH, WRAP).apply { topMargin = dp(14) })
            }
        }
        fill()
        button(R.drawable.mix_ic_edit, "Text") { askText("Text", "Sample text", words, multi = true) { words = it; MixPrefs.putStr("font_text", it); fill() } }
        content.addView(ScrollView(this).apply { addView(all) })
    }

    // ------------------------------------------------------------------ music

    private fun audio(first: File) {
        val songs = first.parentFile?.listFiles().orEmpty().filter { it.extension.lowercase() in MixCategory.extensions.getValue(MixCategory.AUDIO) }.sortedBy { it.name.lowercase() }.ifEmpty { listOf(first) }
        var at = songs.indexOf(first).coerceAtLeast(0)
        val p = MediaPlayer()
        val main = Handler(Looper.getMainLooper())
        val cover = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val name = mixText("", 15f, mc(C.TEXT), true, 2).apply { gravity = Gravity.CENTER }
        val who = mixText("", 12.5f, mc(C.DIM), false, 2).apply { gravity = Gravity.CENTER }
        val now = mixText("00:00:00", 12f, mc(C.DIM), true)
        val total = mixText("00:00:00", 12f, mc(C.DIM), true)
        val seek = SeekBar(this).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(mc(C.ACCENT))
            thumbTintList = android.content.res.ColorStateList.valueOf(mc(C.ACCENT))
        }
        var repeat = MixPrefs.str("music_repeat", "0")
        lateinit var play: ImageView
        fun look() = play.setImageDrawable(mixIcon(if (p.isPlaying) R.drawable.mix_ic_pause else R.drawable.mix_ic_play_arrow, mc(C.ACCENT)))
        fun open(i: Int) {
            at = (i + songs.size) % songs.size
            val f = songs[at]
            runCatching {
                p.reset()
                p.setDataSource(f.path)
                p.prepare()
                p.start()
            }.onFailure { say("This file can't be played") }
            seek.max = p.duration.coerceAtLeast(0)
            total.text = MixFormat.clock(p.duration.toLong().coerceAtLeast(0))
            title(f.name, "${at + 1}/${songs.size}")
            name.text = f.nameWithoutExtension
            who.text = ""
            cover.setImageDrawable(mixIcon(R.drawable.mix_ic_music_note, mc(C.ACCENT)))
            look()
            MixStat.load({
                val m = android.media.MediaMetadataRetriever()
                m.setDataSource(f.path)
                val t = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                val a = listOfNotNull(m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST), m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)).joinToString(" – ")
                val pic = m.embeddedPicture?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
                m.release()
                Triple(t, a, pic)
            }) { r ->
                if (r == null || songs[at] != f || isDestroyed) return@load
                r.first?.let { name.text = it }
                who.text = r.second
                r.third?.let { cover.setImageBitmap(it) }
            }
        }
        p.setOnCompletionListener {
            if (repeat == "1") { p.seekTo(0); p.start() } else if (at < songs.size - 1 || repeat == "2") open(at + 1) else look()
        }
        val tick = object : Runnable {
            override fun run() {
                if (!seek.isPressed) seek.progress = p.currentPosition
                now.text = MixFormat.clock(p.currentPosition.toLong())
                main.postDelayed(this, 400)
            }
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, v: Int, user: Boolean) { if (user) p.seekTo(v) }
            override fun onStartTrackingTouch(b: SeekBar) = Unit
            override fun onStopTrackingTouch(b: SeekBar) = Unit
        })
        end = {
            main.removeCallbacks(tick)
            runCatching { p.release() }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(16), dp(20), dp(10))
            addView(cover, lp(MATCH, 0, 1f))
            addView(name, lp(MATCH, WRAP).apply { topMargin = dp(16) })
            addView(who, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            addView(seek, lp(MATCH, WRAP).apply { topMargin = dp(18) })
            addView(LinearLayout(context).apply {
                addView(now)
                addView(View(context), lp(0, 1, 1f))
                addView(total)
            }, lp(MATCH, WRAP))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                fun b(icon: Int, n: String, size: Float, f: (View) -> Unit) = barButton(icon, n, mc(C.ACCENT), size) { f(it) }.also { addView(it, lp(0, MATCH, 1f)) }
                lateinit var rep: ImageView
                fun rl() = rep.setImageDrawable(mixIcon(R.drawable.mix_ic_sync, if (repeat == "0") mc(C.DIM) else mc(C.ACCENT)))
                rep = b(R.drawable.mix_ic_sync, "Repeat", 21f) {
                    repeat = if (repeat == "0") "2" else if (repeat == "2") "1" else "0"
                    MixPrefs.putStr("music_repeat", repeat)
                    rl()
                    say(if (repeat == "0") "No repeat" else if (repeat == "2") "Repeat all" else "Repeat this one")
                }
                rl()
                b(R.drawable.mix_ic_skip_previous, "Previous", 26f) { open(at - 1) }
                play = b(R.drawable.mix_ic_pause, "Play / Pause", 34f) { if (p.isPlaying) p.pause() else p.start(); look() }
                b(R.drawable.mix_ic_skip_next, "Next", 26f) { open(at + 1) }
                b(R.drawable.mix_ic_playlist_play, "Playlist", 21f) { v -> MixPopup.show(v, songs.mapIndexed { i, s -> MixItem(s.name, radio = i == at) { open(i) } }) }
            }, lp(MATCH, dp(64)).apply { topMargin = dp(8) })
        }
        content.addView(box, ViewGroup.LayoutParams(MATCH, MATCH))
        open(at)
        main.post(tick)
    }

    companion object {
        private const val KIND = "kind"
        const val HEX = "hex"
        const val WEB = "web"
        const val DB = "db"
        const val FONT = "font"
        const val AUDIO = "audio"

        fun open(c: Context, p: Path, kind: String) = MixWindows.launch(c, Intent(c, MixViewActivity::class.java).putExtra(KIND, kind).apply { extraPath = p })
    }
}
