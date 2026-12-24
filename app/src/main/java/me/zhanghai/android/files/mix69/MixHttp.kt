package me.zhanghai.android.files.mix69

import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.guessFromPath

/**
 * Small HTTP + WebDAV server: other devices in the same Wi-Fi open the folder in a browser, or connect it as a network drive.
 */
class MixHttp(private val port: Int, private val root: File, private val user: String, private val password: String, private val writable: Boolean) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    fun start() {
        val s = ServerSocket(port)
        server = s
        pool.execute {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                pool.execute { runCatching { c.use { serve(it) } } }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }
        pool.shutdownNow()
    }

    private class Request(val method: String, val path: String, val headers: Map<String, String>, val body: InputStream) {
        fun head(k: String) = headers[k.lowercase()]
        val length: Long get() = head("content-length")?.toLongOrNull() ?: 0
    }

    private fun line(i: InputStream): String? {
        val b = StringBuilder()
        while (true) {
            val c = i.read()
            if (c < 0) return if (b.isEmpty()) null else b.toString()
            if (c == '\n'.code) return b.toString().trimEnd('\r')
            if (b.length > 16000) return null
            b.append(c.toChar())
        }
    }

    private fun serve(s: Socket) {
        s.soTimeout = 60_000
        val input = BufferedInputStream(s.getInputStream(), 1 shl 16)
        val out = BufferedOutputStream(s.getOutputStream(), 1 shl 16)
        while (true) {
            val first = line(input)?.split(' ') ?: return
            if (first.size < 2) return
            val h = HashMap<String, String>()
            while (true) {
                val l = line(input) ?: return
                if (l.isEmpty()) break
                h[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim()
            }
            if (h["expect"]?.lowercase() == "100-continue") {
                out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
                out.flush()
            }
            val raw = first[1].substringBefore('?').let { if (it.startsWith("http")) "/" + it.substringAfter("://").substringAfter('/', "") else it }
            val body: InputStream = if (h["transfer-encoding"]?.lowercase() == "chunked") Chunked(input) else Limited(input, h["content-length"]?.toLongOrNull() ?: 0)
            val r = Request(first[0].uppercase(), URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8"), h, body)
            val keep = h["connection"]?.lowercase() != "close" && !(first.getOrNull(2) == "HTTP/1.0")
            try {
                handle(r, out)
            } catch (e: Exception) {
                runCatching { send(out, 500, e.message ?: "error") }
            }
            // what the client sent and nobody read
            val skip = ByteArray(8192)
            while (body.read(skip) > 0) Unit
            out.flush()
            if (!keep) return
        }
    }

    private class Limited(private val i: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int {
            if (left <= 0) return -1
            left--
            return i.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            return n
        }
    }

    private inner class Chunked(private val i: InputStream) : InputStream() {
        private var left = 0L
        private var end = false
        private fun next() {
            if (end || left > 0) return
            var l = line(i) ?: "0"
            if (l.isEmpty()) l = line(i) ?: "0"
            left = l.substringBefore(';').trim().toLongOrNull(16) ?: 0
            if (left == 0L) {
                end = true
                while (true) if (line(i).isNullOrEmpty()) break
            }
        }

        override fun read(): Int {
            next()
            if (end) return -1
            left--
            return i.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            next()
            if (end) return -1
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            return n
        }
    }

    private val reasons = mapOf(
        200 to "OK", 201 to "Created", 204 to "No Content", 206 to "Partial Content", 207 to "Multi-Status", 301 to "Moved Permanently", 401 to "Unauthorized", 403 to "Forbidden",
        404 to "Not Found", 405 to "Method Not Allowed", 409 to "Conflict", 412 to "Precondition Failed", 416 to "Range Not Satisfiable", 500 to "Error",
    )

    private fun send(out: OutputStream, code: Int, text: String, type: String = "text/plain; charset=utf-8", more: List<String> = emptyList(), head: Boolean = false) {
        val b = text.toByteArray()
        out.write(("HTTP/1.1 $code ${reasons[code] ?: ""}\r\nContent-Type: $type\r\nContent-Length: ${b.size}\r\n" + more.joinToString("") { "$it\r\n" } + "\r\n").toByteArray())
        if (!head) out.write(b)
    }

    private fun allowed(r: Request): Boolean {
        if (password.isEmpty()) return true
        val a = r.head("authorization") ?: return false
        if (!a.startsWith("Basic ", true)) return false
        val t = runCatching { String(Base64.decode(a.substring(6).trim(), Base64.DEFAULT)) }.getOrDefault("")
        return t.substringBefore(':') == user && t.substringAfter(':') == password
    }

    private fun handle(r: Request, out: OutputStream) {
        // links made with "Share local link" work without the password, but only for that file
        if (r.path.startsWith("/s/")) {
            val parts = r.path.removePrefix("/s/").split('/', limit = 3)
            val base = shared[parts[0]]
            val f = base?.let { b -> if (parts.size > 2 && parts[2].isNotEmpty()) File(b, parts[2]) else b }
            when {
                f == null || !f.exists() || !(f.canonicalPath + "/").startsWith(base.canonicalPath + "/") -> send(out, 404, "This link is not valid any more")
                r.method != "GET" && r.method != "HEAD" -> send(out, 405, "")
                f.isDirectory -> if (r.path.endsWith("/")) page(r, f, out, false) else send(out, 301, "", more = listOf("Location: " + link(r.path + "/")))
                else -> file(r, f, out)
            }
            return
        }
        if (!allowed(r)) {
            send(out, 401, "Name and password needed", more = listOf("WWW-Authenticate: Basic realm=\"69-Material Files\", charset=\"UTF-8\""))
            return
        }
        val f = File(root, r.path.trim('/'))
        if (!(f.canonicalPath + "/").startsWith(root.canonicalPath.trimEnd('/') + "/")) {
            send(out, 403, "")
            return
        }
        when (r.method) {
            "OPTIONS" -> send(out, 200, "", more = listOf("DAV: 1, 2", "MS-Author-Via: DAV", "Allow: OPTIONS, GET, HEAD, PROPFIND" + if (writable) ", PUT, DELETE, MKCOL, MOVE, COPY, PROPPATCH, LOCK, UNLOCK" else ""))
            "GET", "HEAD" -> when {
                !f.exists() -> send(out, 404, "Not found", head = r.method == "HEAD")
                f.isDirectory -> if (r.path.endsWith("/")) page(r, f, out, writable) else send(out, 301, "", more = listOf("Location: " + link(r.path + "/")))
                else -> file(r, f, out)
            }
            "PROPFIND" -> if (!f.exists()) send(out, 404, "") else propfind(r, f, out)
            else -> if (!writable) send(out, 403, "Read only") else change(r, f, out)
        }
    }

    private fun change(r: Request, f: File, out: OutputStream) {
        when (r.method) {
            "PUT" -> {
                val new = !f.exists()
                if (f.parentFile?.isDirectory != true) {
                    send(out, 409, "")
                    return
                }
                val tmp = File(f.parentFile, ".${f.name}.part")
                tmp.outputStream().use { r.body.copyTo(it, 1 shl 16) }
                if (f.exists()) f.delete()
                if (tmp.renameTo(f)) send(out, if (new) 201 else 204, "") else send(out, 500, "")
            }
            "DELETE" -> send(out, if (!f.exists()) 404 else if (f == root) 403 else if (f.deleteRecursively()) 204 else 500, "")
            "MKCOL" -> send(out, if (f.exists()) 405 else if (f.mkdir()) 201 else 409, "")
            "MOVE", "COPY" -> {
                val to = r.head("destination")?.let { d -> File(root, URLDecoder.decode(("/" + d.substringAfter("://").substringAfter('/', "")).replace("+", "%2B"), "UTF-8").trim('/')) }
                when {
                    to == null || !f.exists() || !(to.canonicalPath + "/").startsWith(root.canonicalPath.trimEnd('/') + "/") -> send(out, 409, "")
                    to.exists() && r.head("overwrite")?.uppercase() == "F" -> send(out, 412, "")
                    else -> {
                        val there = to.exists()
                        if (there && to.canonicalPath != f.canonicalPath) to.deleteRecursively()
                        val ok = if (r.method == "MOVE") f.renameTo(to) || (f.copyRecursively(to, true) && f.deleteRecursively()) else f.copyRecursively(to, true)
                        send(out, if (!ok) 500 else if (there) 204 else 201, "")
                    }
                }
            }
            "PROPPATCH" -> send(out, 207, "$XML<D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>${link(r.path)}</D:href><D:propstat><D:prop/><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response></D:multistatus>", DAV)
            "LOCK" -> {
                val t = "opaquelocktoken:" + java.util.UUID.randomUUID()
                send(
                    out, 200,
                    "$XML<D:prop xmlns:D=\"DAV:\"><D:lockdiscovery><D:activelock><D:locktype><D:write/></D:locktype><D:lockscope><D:exclusive/></D:lockscope><D:depth>0</D:depth>" +
                        "<D:timeout>Second-3600</D:timeout><D:locktoken><D:href>$t</D:href></D:locktoken></D:activelock></D:lockdiscovery></D:prop>",
                    DAV, listOf("Lock-Token: <$t>"),
                )
            }
            "UNLOCK" -> send(out, 204, "")
            else -> send(out, 405, "")
        }
    }

    private fun link(path: String): String = path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun http(ms: Long): String = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT") }.format(Date(ms))

    private fun propfind(r: Request, f: File, out: OutputStream) {
        val list = ArrayList<Pair<String, File>>()
        val base = "/" + r.path.trim('/')
        list.add((if (f.isDirectory && base != "/") "$base/" else base) to f)
        if (f.isDirectory && r.head("depth") != "0") f.listFiles().orEmpty().forEach { list.add(base.trimEnd('/') + "/" + it.name + (if (it.isDirectory) "/" else "") to it) }
        val b = StringBuilder(XML).append("<D:multistatus xmlns:D=\"DAV:\">")
        for ((p, x) in list) {
            b.append("<D:response><D:href>").append(esc(link(p))).append("</D:href><D:propstat><D:prop><D:displayname>").append(esc(x.name)).append("</D:displayname>")
                .append("<D:getlastmodified>").append(http(x.lastModified())).append("</D:getlastmodified>")
            if (x.isDirectory) b.append("<D:resourcetype><D:collection/></D:resourcetype>")
            else b.append("<D:resourcetype/><D:getcontentlength>").append(x.length()).append("</D:getcontentlength><D:getcontenttype>").append(MimeType.guessFromPath(x.name).value)
                .append("</D:getcontenttype><D:getetag>\"").append(x.length()).append('-').append(x.lastModified()).append("\"</D:getetag>")
            b.append("</D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>")
        }
        b.append("</D:multistatus>")
        send(out, 207, b.toString(), DAV)
    }

    private fun file(r: Request, f: File, out: OutputStream) {
        val size = f.length()
        var from = 0L
        var to = size - 1
        var part = false
        r.head("range")?.takeIf { it.startsWith("bytes=") }?.let { h ->
            val (a, b) = h.removePrefix("bytes=").substringBefore(',').split('-', limit = 2).let { it[0].trim() to it.getOrElse(1) { "" }.trim() }
            if (a.isEmpty()) from = (size - (b.toLongOrNull() ?: 0)).coerceAtLeast(0) else {
                from = a.toLongOrNull() ?: 0
                b.toLongOrNull()?.let { to = minOf(it, size - 1) }
            }
            part = true
        }
        if (part && (from > to || from >= size)) {
            send(out, 416, "", more = listOf("Content-Range: bytes */$size"))
            return
        }
        val n = to - from + 1
        out.write(
            ("HTTP/1.1 ${if (part) "206 Partial Content" else "200 OK"}\r\nContent-Type: ${MimeType.guessFromPath(f.name).value}\r\nContent-Length: $n\r\nAccept-Ranges: bytes\r\n" +
                "Last-Modified: ${http(f.lastModified())}\r\n" + (if (part) "Content-Range: bytes $from-$to/$size\r\n" else "") + "\r\n").toByteArray(),
        )
        if (r.method == "HEAD") return
        RandomAccessFile(f, "r").use { x ->
            x.seek(from)
            val buf = ByteArray(1 shl 17)
            var left = n
            while (left > 0) {
                val k = x.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (k <= 0) break
                out.write(buf, 0, k)
                left -= k
            }
        }
    }

    /** The folder as a page for a browser. */
    private fun page(r: Request, dir: File, out: OutputStream, upload: Boolean) {
        val files = dir.listFiles().orEmpty().filter { !it.name.startsWith(".") }.sortedWith(compareBy<File> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        val rows = files.joinToString("") { f ->
            val h = esc(link(f.name)) + if (f.isDirectory) "/" else ""
            "<a class=r href=\"$h\"><b>${if (f.isDirectory) "▸ " else ""}${esc(f.name)}</b><i>${if (f.isDirectory) "folder" else MixFormat.size(f.length())}</i></a>"
        }
        val up = if (r.path.trim('/').isEmpty() || (r.path.startsWith("/s/") && r.path.trim('/').count { it == '/' } < 3)) "" else "<a class=r href=\"../\"><b>..</b><i></i></a>"
        val send = if (!upload) "" else "<label class=u>Send files here<input type=file multiple onchange=\"up(this.files)\"></label><div id=m></div><script>async function up(l){for(const f of l){" +
            "m.textContent='Sending '+f.name+'…';const x=await fetch(encodeURIComponent(f.name),{method:'PUT',body:f});if(!x.ok){m.textContent='Failed: '+f.name;return}}location.reload()}</script>"
        send(
            out, 200,
            "<!doctype html><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>${esc(dir.name)}</title><style>body{margin:0;background:#000;color:#aaa;font:15px system-ui}" +
                "h1{font-size:17px;color:#25ff57;padding:12px 16px;margin:0}.r{display:flex;justify-content:space-between;gap:16px;padding:11px 16px;color:#ccc;text-decoration:none;border-top:1px solid #161616;word-break:break-word}" +
                ".r:hover{background:#0d6622;color:#fff}i{color:#666;font-style:normal;white-space:nowrap}.u{display:inline-block;margin:8px 16px 14px;padding:9px 16px;background:#083913;color:#ccc}input{display:none}#m{padding:0 16px}</style>" +
                "<h1>${esc(if (r.path.trim('/').isEmpty()) "Files" else dir.name)}</h1>$send$up$rows",
            "text/html; charset=utf-8", head = r.method == "HEAD",
        )
    }

    companion object {
        private const val XML = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
        private const val DAV = "application/xml; charset=utf-8"

        /** token to file, for "Share local link" */
        val shared = ConcurrentHashMap<String, File>()

        fun address(): String? = runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { n -> n.inetAddresses.toList().map { n.name to it } }
                .filter { (_, a): Pair<String, InetAddress> -> a is java.net.Inet4Address && a.isSiteLocalAddress }
                .sortedBy { (n, _) -> if (n.startsWith("wlan")) 0 else if (n.startsWith("ap") || n.startsWith("swlan")) 1 else 2 }.firstOrNull()?.second?.hostAddress
        }.getOrNull()
    }
}
