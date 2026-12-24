package me.zhanghai.android.files.mix69

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.FileListActivity
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.ftpserver.FtpServerActivity
import me.zhanghai.android.files.ftpserver.FtpServerService
import me.zhanghai.android.files.ftpserver.FtpServerUrl

/** "Servers": other devices in the Wi-Fi reach the files of this phone. */
object MixServers {
    var port: Int
        get() = MixPrefs.str("http_port", "8080").toIntOrNull() ?: 8080
        set(v) = MixPrefs.putStr("http_port", v.toString())

    val httpUrl: String get() = "http://${MixHttp.address() ?: "?"}:$port/"

    fun items(c: Context): List<MixItem> {
        val ftp = FtpServerService.stateLiveData.value.let { it == FtpServerService.State.RUNNING || it == FtpServerService.State.STARTING }
        val http = MixServerService.running
        return listOf(
            MixItem(
                (if (ftp) "Stop" else "Start") + " FTP Server", subtitle = if (ftp) FtpServerUrl.getUrl() else null, sideIcon = R.drawable.mix_ic_edit,
                onSide = { c.startActivity(Intent(c, FtpServerActivity::class.java)) },
            ) {
                FtpServerService.toggle(c)
                if (!ftp) c.say("FTP: " + (FtpServerUrl.getUrl() ?: "connect to a Wi-Fi first"))
            },
            MixItem((if (http) "Stop" else "Start") + " HTTP/WebDav Server", subtitle = if (http) httpUrl else null, sideIcon = R.drawable.mix_ic_edit, onSide = { config(c) }) {
                if (http) c.stopService(Intent(c, MixServerService::class.java)) else start(c, true)
            },
        )
    }

    fun start(c: Context, tell: Boolean) {
        if (MixHttp.address() == null) {
            c.say("Connect to a Wi-Fi first")
            return
        }
        ContextCompat.startForegroundService(c, Intent(c, MixServerService::class.java))
        if (tell) MixDialog(c, "HTTP/WebDav Server").apply {
            text("Open this address in a browser on another device in the same Wi-Fi:")
            text(httpUrl, mc(C.ACCENT), 16f, true).setOnClickListener { MixWindows.copyText(c, httpUrl, "Address copied") }
            text("In Windows: This PC > Map network drive, with the same address.", mc(C.DIM), 11.5f)
            val pass = MixPrefs.str("http_password")
            text(if (pass.isEmpty()) "No password is set: everyone in this Wi-Fi can open it. The pencil next to the server sets one." else "Name: ${MixPrefs.str("http_user", "admin")}   Password: $pass", mc(C.DIM), 11.5f)
            button("Copy") { MixWindows.copyText(c, httpUrl, "Address copied") }
            button("OK")
            show()
        }
    }

    fun config(c: Context) {
        MixDialog(c, "HTTP/WebDav Server").apply {
            val port = MixField(c, "Port", this@MixServers.port.toString(), number = true)
            val user = MixField(c, "Name", MixPrefs.str("http_user", "admin"))
            val pass = MixField(c, "Password (empty = none)", MixPrefs.str("http_password"))
            var dir = MixPrefs.str("http_root", "/storage/emulated/0")
            add(port, top = 4f)
            add(user, top = 6f)
            add(pass, top = 6f)
            text("Folder", mc(C.PATH_TEXT), 10.5f, true)
            val where = text(dir, mc(C.ACCENT), 13f, true, 2f)
            where.setOnClickListener { MixPicker.show(c, "Choose a folder", MixPlace.path(dir)) { dir = it.toString(); where.text = dir } }
            var write = MixPrefs.str("http_write", "1") == "1"
            check("Others may change, add and delete files", write, left = true) { write = it }
            button("Cancel")
            button("Save") {
                this@MixServers.port = port.value.toIntOrNull()?.coerceIn(1025, 65535) ?: 8080
                MixPrefs.putStr("http_user", user.value.trim().ifEmpty { "admin" })
                MixPrefs.putStr("http_password", pass.value)
                MixPrefs.putStr("http_root", dir)
                MixPrefs.putStr("http_write", if (write) "1" else "0")
                if (MixServerService.running) {
                    c.stopService(Intent(c, MixServerService::class.java))
                    MixStat.ui { start(c, false) }
                }
                c.say("Saved")
            }
            show()
        }
    }

    /** A link that works for everyone in the Wi-Fi while the app's server runs. */
    fun shareLink(s: MixFragment, files: List<FileItem>) {
        val ip = MixHttp.address()
        if (ip == null) {
            s.say("Connect to a Wi-Fi first")
            return
        }
        if (!MixServerService.running) start(s.ctx, false)
        val links = files.map { f ->
            val token = java.util.UUID.randomUUID().toString().take(8)
            MixHttp.shared[token] = File(f.path.toString())
            "http://$ip:$port/s/$token/" + if (f.attributes.isDirectory) "" else java.net.URLEncoder.encode(f.name, "UTF-8").replace("+", "%20").let { "?$it" }
        }
        val text = links.joinToString("\n")
        s.pane?.clearMarks()
        MixDialog(s.ctx, "Share local link").apply {
            text("Works in the same Wi-Fi until the server is stopped:")
            text(text, mc(C.ACCENT), 13.5f, true).setTextIsSelectable(true)
            button("Copy") { MixWindows.copyText(s.ctx, text, "Link copied") }
            button("Share") { MixWindows.launch(s.ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
            show()
        }
    }
}

/** Keeps the HTTP server alive while the app is in the background. */
class MixServerService : Service() {
    private var http: MixHttp? = null
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "HTTP/WebDav Server", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.mix_ic_wifi_tethering).setColor(mc(C.ACCENT)).setContentTitle("HTTP/WebDav Server")
            .setContentText(MixServers.httpUrl).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 6902, Intent(this, FileListActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, "Stop", PendingIntent.getService(this, 6903, Intent(this, MixServerService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build()
        ServiceCompat.startForeground(this, 6902, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (http == null) {
            val h = MixHttp(
                MixServers.port, File(MixPrefs.str("http_root", "/storage/emulated/0")), MixPrefs.str("http_user", "admin"), MixPrefs.str("http_password"), MixPrefs.str("http_write", "1") == "1",
            )
            running = true
            http = h
            lock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mix69:http").also { it.acquire(12 * 3600_000L) }
            MixStat.load({ h.start() }) {
                if (it == null) {
                    say("Port ${MixServers.port} is already used – choose another one (pencil)")
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        val h = http
        MixStat.background { h?.stop() }
        http = null
        runCatching { lock?.release() }
        MixHttp.shared.clear()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "mix_server"
        private const val STOP = "stop"

        @Volatile
        var running = false
            private set
    }
}
