package me.zhanghai.android.files.mix69

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.io.File
import java.util.concurrent.TimeUnit

/** Run a command, and "Open in terminal". */
object MixShell {
    private const val TERMUX = "com.termux"

    fun openTerminal(c: Context, dir: String) {
        val pm = c.packageManager
        val here = pm.queryIntentActivities(Intent(Intent.ACTION_SEND).setType("*/*"), 0).firstOrNull { it.activityInfo.name.endsWith(".TermHere") }?.activityInfo
        val known = listOf(TERMUX, "jackpal.androidterm", "com.offsec.nethunter", "com.termoneplus", "yarolegovich.materialterminal")
        val app = known.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
        when {
            here != null && here.packageName != TERMUX -> MixWindows.launch(
                c, Intent(Intent.ACTION_SEND).setComponent(ComponentName(here.packageName, here.name)).putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse(dir)),
            )
            app == TERMUX && c.checkSelfPermission("com.termux.permission.RUN_COMMAND") == android.content.pm.PackageManager.PERMISSION_GRANTED -> runCatching {
                c.startService(Intent("com.termux.RUN_COMMAND").setClassName(TERMUX, "com.termux.app.RunCommandService").apply {
                    putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/login")
                    putExtra("com.termux.RUN_COMMAND_WORKDIR", dir)
                    putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
                    putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
                })
            }.onFailure { paste(c, app, dir) }
            app != null -> paste(c, app, dir)
            else -> c.say("No terminal app is installed (Termux works well)")
        }
    }

    private fun paste(c: Context, app: String, dir: String) {
        MixWindows.copyText(c, "cd \"$dir\"", "Copied: cd … – paste it in the terminal")
        c.packageManager.getLaunchIntentForPackage(app)?.let { MixWindows.launch(c, it) }
    }

    class Result(val code: Int, val out: String, val err: String)

    fun run(command: String, dir: String?, seconds: Long = 60): Result {
        val p = ProcessBuilder("sh", "-c", command).apply { dir?.let { if (File(it).isDirectory) directory(File(it)) } }.start()
        val out = StringBuffer()
        val err = StringBuffer()
        fun pump(s: java.io.InputStream, to: StringBuffer) = Thread {
            runCatching { s.bufferedReader().forEachLine { if (to.length < 200_000) to.append(it).append('\n') } }
        }.apply { start() }
        val a = pump(p.inputStream, out)
        val b = pump(p.errorStream, err)
        p.outputStream.close()
        if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
            p.destroy()
            err.append("\nStopped after $seconds seconds")
        }
        a.join(500)
        b.join(500)
        return Result(runCatching { p.exitValue() }.getOrDefault(-1), out.toString(), err.toString())
    }

    /** Main menu > Execute. */
    fun window(c: Context, dir: String?, command: String = "") {
        MixDialog(c, "Execute", wide = true).apply {
            val cmd = MixField(c, "Command", command.ifEmpty { MixPrefs.str("last_command", "ls -l") }, multi = true)
            add(cmd, top = 2f)
            text("in " + (dir ?: "/"), mc(C.DIM), 11f)
            text("STDOUT", bold = true, top = 10f)
            val out = text("", mc(C.DIM), 11.5f).apply {
                typeface = android.graphics.Typeface.MONOSPACE
                setTextIsSelectable(true)
            }
            text("STDERR", bold = true, top = 10f)
            val err = text("", mc(C.DIM), 11.5f).apply {
                typeface = android.graphics.Typeface.MONOSPACE
                setTextIsSelectable(true)
            }
            button("Copy", keep = true) { MixWindows.copyText(c, out.text.toString() + err.text) }
            button("Run", keep = true) {
                MixPrefs.putStr("last_command", cmd.value)
                out.text = "…"
                err.text = ""
                MixStat.load({ run(cmd.value, dir) }) { r ->
                    out.text = r?.out?.ifEmpty { "(nothing)" } ?: "It could not be started"
                    err.text = r?.let { it.err + if (it.code != 0) "\nexit code ${it.code}" else "" }
                }
            }
            show()
        }
    }
}
