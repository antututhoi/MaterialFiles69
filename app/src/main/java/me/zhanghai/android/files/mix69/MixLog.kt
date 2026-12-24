package me.zhanghai.android.files.mix69

import android.content.Context
import android.os.Build
import java8.nio.file.Paths
import java.io.File
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.asMimeType

/** Main menu > Send log. */
object MixLog {
    private fun write(c: Context): File {
        val f = File(c.cacheDir, "69-material-files-log.txt")
        val log = MixShell.run("logcat -d -v time -t 3000 --pid=${android.os.Process.myPid()}", null, 15)
        f.writeText("69-Material Files ${BuildConfig.VERSION_NAME}\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n" + log.out + log.err)
        return f
    }

    fun show(c: Context) {
        MixDialog(c, "Send log").apply {
            fun go(f: (File) -> Unit) {
                dismiss()
                MixStat.load({ write(c) }) { if (it == null) c.say("The log can't be read") else f(it) }
            }
            row("Open with…") { go { MixWindows.view(c, Paths.get(it.path), "text/plain".asMimeType(), { i -> i }) } }
            row("Share…") { go { MixWindows.share(c, listOf(Paths.get(it.path) to "text/plain".asMimeType())) } }
            show()
        }
    }

    @Suppress("unused")
    private val keep = MimeType.ANY
}
