package me.zhanghai.android.files.mix69

import android.app.TimePickerDialog
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import java.io.File
import java.util.Calendar
import me.zhanghai.android.files.R
import org.json.JSONArray
import org.json.JSONObject

/** Settings > AUTO TASKS: copy or move folders by themselves, every day or every few hours. Only folders on the phone. */
object MixAuto {
    class Task(
        val id: Int, var name: String, var move: Boolean, var from: String, var to: String, var mode: Int, var every: Int, var at: Int,
        var wifi: Boolean, var charging: Boolean, var on: Boolean, var last: String = "",
    ) {
        fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("move", move).put("from", from).put("to", to).put("mode", mode)
            .put("every", every).put("at", at).put("wifi", wifi).put("charging", charging).put("on", on).put("last", last)

        val time get() = "%02d:%02d".format(at / 60, at % 60)
        val plan get() = if (every == 0) "Only by hand" else if (every == 24) "Every day at $time" else if (every == 1) "Every hour" else "Every $every hours"
    }

    /** what happens to a file that is already there */
    val modes = listOf("Replace when different", "Skip", "Keep both")
    private val times = listOf(24 to "Every day", 12 to "Every 12 hours", 6 to "Every 6 hours", 1 to "Every hour", 0 to "Only by hand")
    private const val BASE = 696900

    @Synchronized
    fun all(): List<Task> = runCatching {
        val a = JSONArray(MixPrefs.str("auto", "[]"))
        (0 until a.length()).map { i ->
            a.getJSONObject(i).run {
                Task(
                    getInt("id"), getString("name"), getBoolean("move"), getString("from"), getString("to"), getInt("mode"), getInt("every"), getInt("at"),
                    getBoolean("wifi"), getBoolean("charging"), getBoolean("on"), optString("last"),
                )
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun put(l: List<Task>) = MixPrefs.putStr("auto", JSONArray(l.map { it.json() }).toString())

    fun find(id: Int) = all().find { it.id == id }
    fun save(t: Task) = put(all().filter { it.id != t.id } + t)

    fun summary(): String = all().let { l -> if (l.isEmpty()) "Copy or move folders by themselves" else "${l.count { it.on }} of ${l.size} on" }

    fun schedule(c: Context, t: Task) {
        val s = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        s.cancel(BASE + t.id)
        if (!t.on || t.every == 0) return
        val now = System.currentTimeMillis()
        val next = if (t.every == 24) Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, t.at / 60)
            set(Calendar.MINUTE, t.at % 60)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= now + 30_000) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis - now else t.every * 3600_000L
        val b = JobInfo.Builder(BASE + t.id, ComponentName(c, MixAutoService::class.java)).setMinimumLatency(next).setPersisted(true).setRequiresCharging(t.charging)
        if (t.wifi) b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
        s.schedule(b.build())
    }

    fun idOf(p: JobParameters) = p.jobId - BASE

    /** Does the task. Moved files are only deleted after their copy has the same size. */
    fun run(t: Task, stop: () -> Boolean = { false }): String {
        val from = File(t.from)
        val to = File(t.to)
        var n = 0
        var bad = 0
        val result = when {
            !from.isDirectory -> "The folder ${t.from} is not there"
            (to.canonicalPath + "/").startsWith(from.canonicalPath + "/") -> "The target is inside the source"
            else -> {
                for (f in from.walkTopDown().filter { it.isFile }.toList()) {
                    if (stop()) break
                    runCatching {
                        var out = File(to, f.relativeTo(from).path)
                        val same = out.exists() && out.length() == f.length() && out.lastModified() / 2000 == f.lastModified() / 2000
                        if (out.exists() && !same) when (t.mode) {
                            1 -> return@runCatching
                            2 -> {
                                var i = 1
                                while (out.exists()) out = File(out.parentFile, "${f.nameWithoutExtension} (${i++})" + if (f.extension.isEmpty()) "" else "." + f.extension)
                            }
                        }
                        if (!same) {
                            check(out.parentFile!!.isDirectory || out.parentFile!!.mkdirs())
                            val part = File(out.parentFile, ".${out.name}.part")
                            try {
                                f.inputStream().use { i -> part.outputStream().use { i.copyTo(it, 1 shl 17) } }
                                check(part.length() == f.length())
                                part.setLastModified(f.lastModified())
                                check(part.renameTo(out))
                            } finally {
                                part.delete()
                            }
                            n++
                        }
                        if (t.move) check(f.delete())
                    }.onFailure { bad++ }
                }
                "$n files ${if (t.move) "moved" else "copied"}" + if (bad > 0) ", $bad failed" else ""
            }
        }
        find(t.id)?.let {
            it.last = "${MixFormat.dateLong(System.currentTimeMillis())}: $result"
            save(it)
        }
        return result
    }

    fun window(c: Context, done: () -> Unit = {}) {
        MixDialog(c, "Auto tasks").apply {
            val l = all().sortedBy { it.id }
            if (l.isEmpty()) text("Nothing here yet. A task copies or moves a folder at a set time.", mc(C.DIM), 12f)
            for (t in l) {
                val line = (if (t.move) "Move" else "Copy") + "  ${t.from}\nto  ${t.to}\n${t.plan}" + if (t.last.isEmpty()) "" else "\n${t.last}"
                add(LinearLayout(c).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(MixCheckRow(c, t.name, t.on, line, true) {
                        t.on = it
                        save(t)
                        schedule(c, t)
                    }, lp(0, WRAP, 1f))
                    addView(c.iconView(R.drawable.mix_ic_play_arrow, mc(C.ACCENT), 22f, 38f).apply {
                        contentDescription = "Run now"
                        background = pressBg()
                        setOnClickListener {
                            c.say("Started: ${t.name}")
                            MixStat.load({ run(t) }) { r -> c.say(r ?: "It didn't work") }
                        }
                    })
                    addView(c.iconView(R.drawable.mix_ic_edit, mc(C.ACCENT), 20f, 38f).apply {
                        contentDescription = "Edit"
                        background = pressBg()
                        setOnClickListener {
                            dismiss()
                            edit(c, t, done)
                        }
                    })
                }, top = 4f)
            }
            button("New task") { edit(c, null, done) }
            button("OK")
            dialog.setOnDismissListener { done() }
            show()
        }
    }

    private fun edit(c: Context, old: Task?, done: () -> Unit) {
        MixDialog(c, if (old == null) "New task" else "Edit task").apply {
            val name = MixField(c, "Name", old?.name ?: "My task")
            add(name, top = 2f)
            val what = MixRadioGroup(c, listOf("Copy", "Move"), if (old?.move == true) 1 else 0)
            add(what, top = 4f)
            var from = old?.from.orEmpty()
            var to = old?.to.orEmpty()
            fun folder(label: String, now: String, set: (String) -> Unit) {
                val t = text("$label: ${now.ifEmpty { "choose…" }}", mc(C.ACCENT), 13f, true)
                t.setOnClickListener {
                    MixPicker.show(c, label, now.ifEmpty { null }?.let { MixPlace.path(it) }) { p ->
                        if (!p.toString().startsWith("/") || MixPlace.of(p) != p.toString()) c.say("Only folders on the phone or SD card") else {
                            set(p.toString())
                            t.text = "$label: $p"
                        }
                    }
                }
            }
            folder("From", from) { from = it }
            folder("To", to) { to = it }
            text("If a file is already there", bold = true, size = 12f)
            val mode = MixDropDown(c, modes, old?.mode ?: 0)
            add(mode)
            var at = old?.at ?: 180
            val time = c.mixText("At %02d:%02d".format(at / 60, at % 60), 13.5f, mc(C.ACCENT), true)
            time.setOnClickListener {
                TimePickerDialog(c, { _, h, m ->
                    at = h * 60 + m
                    time.text = "At %02d:%02d".format(h, m)
                }, at / 60, at % 60, true).show()
            }
            val every = MixDropDown(c, times.map { it.second }, times.indexOfFirst { it.first == (old?.every ?: 24) }.coerceAtLeast(0)) { i ->
                time.visibility = if (times[i].first == 24) android.view.View.VISIBLE else android.view.View.GONE
            }
            time.visibility = if ((old?.every ?: 24) == 24) android.view.View.VISIBLE else android.view.View.GONE
            add(every, top = 4f)
            add(time, c.dp(34))
            var wifi = old?.wifi ?: false
            var charging = old?.charging ?: false
            check("Only in Wi-Fi", wifi, left = true) { wifi = it }
            check("Only while charging", charging, left = true) { charging = it }
            if (old != null) button("Delete") {
                schedule(c, old.apply { on = false })
                put(all().filter { it.id != old.id })
                window(c, done)
            }
            button("Cancel")
            button("Save", keep = true) {
                if (from.isEmpty() || to.isEmpty()) {
                    c.say("Choose both folders")
                    return@button
                }
                val t = Task(
                    old?.id ?: ((all().maxOfOrNull { it.id } ?: 0) + 1), name.value.trim().ifEmpty { "My task" }, what.selected == 1, from, to, mode.selected,
                    times[every.selected].first, at, wifi, charging, old?.on ?: true, old?.last.orEmpty(),
                )
                save(t)
                schedule(c, t)
                dismiss()
                window(c, done)
            }
            show()
        }
    }
}

class MixAutoService : JobService() {
    @Volatile
    private var stopped = false

    override fun onStartJob(p: JobParameters): Boolean {
        val t = MixAuto.find(MixAuto.idOf(p)) ?: return false
        if (!t.on) return false
        Thread {
            runCatching { MixAuto.run(t) { stopped } }
            MixAuto.find(t.id)?.let { MixAuto.schedule(applicationContext, it) }
            if (!stopped) jobFinished(p, false)
        }.start()
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean {
        stopped = true
        return false
    }
}
