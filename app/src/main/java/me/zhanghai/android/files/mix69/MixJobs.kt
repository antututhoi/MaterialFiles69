package me.zhanghai.android.files.mix69

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.app.NotificationCompat
import java8.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.filejob.ArchiveFileJob
import me.zhanghai.android.files.filejob.CopyFileJob
import me.zhanghai.android.files.filejob.DeleteFileJob
import me.zhanghai.android.files.filejob.FileJob
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filejob.MoveFileJob
import me.zhanghai.android.files.filelist.FileListActivity
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.mod69.Mod69Pause
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** Copy / move / delete / archive jobs as MiXplorer shows them: numbers, speed, time, a window and a "finished" message. */
object MixJobs {
    class Job(val id: Int, val number: Int, val verb: String, val past: String, val sources: List<Path>, val target: Path?) {
        val started = System.currentTimeMillis()
        @Volatile var folders = 0
        @Volatile var files = 0
        @Volatile var total = 0L
        @Volatile var done = 0L
        @Volatile var totalCount = 0
        @Volatile var doneCount = 0
        @Volatile var current = ""
        @Volatile var counting = true
        @Volatile var finished = 0L
        @Volatile var problem: String? = null
        @Volatile var cancelled = false
        /** counted by files, not by size (delete) */
        val byCount get() = target == null

        // speed over the last seconds
        private val marks = ArrayDeque<Pair<Long, Long>>()
        @Synchronized
        fun mark() {
            val now = System.currentTimeMillis()
            if (marks.isEmpty() || now - marks.last().first > 300) marks.addLast(now to done)
            while (marks.size > 2 && now - marks.first().first > 5000) marks.removeFirst()
        }

        val speed: Long
            @Synchronized get() {
                if (marks.size < 2) return 0
                val a = marks.first()
                val b = marks.last()
                return if (b.first > a.first) (b.second - a.second) * 1000 / (b.first - a.first) else 0
            }

        val what: String get() = if (folders + files > 0) MixFormat.count(folders, files) else MixFormat.items(sources.size)
        val title: String get() = "$verb $what"
        val part: Float
            get() = when {
                counting -> -1f
                byCount -> if (totalCount > 0) doneCount.toFloat() / totalCount else -1f
                total > 0 -> (done.toFloat() / total).coerceIn(0f, 1f)
                totalCount > 0 -> doneCount.toFloat() / totalCount
                else -> -1f
            }
        val left: Long
            get() {
                val s = speed
                return if (!byCount && s > 0 && total > done) (total - done) * 1000 / s else -1
            }
        val summary: String
            get() = when {
                cancelled -> "$what – stopped"
                problem != null -> "$what – $problem"
                else -> "$what $past  ${MixFormat.time(finished - started)}"
            }
        val paused get() = Mod69Pause.isPaused(id)
    }

    private val main = Handler(Looper.getMainLooper())
    private val numbers = AtomicInteger(0)
    fun nextNumber() = numbers.incrementAndGet()

    /** numbers given to a task when it was put on the list, by its files */
    private val reserved = HashMap<String, Int>()
    private fun key(sources: List<Path>) = sources.map { it.toString() }.sorted().joinToString("\n")
    fun reserve(sources: List<Path>, number: Int) = synchronized(reserved) { reserved[key(sources)] = number }

    val running = CopyOnWriteArrayList<Job>()
    private val byId = java.util.concurrent.ConcurrentHashMap<Int, Job>()
    fun of(id: Int): Job? = byId[id]

    fun interface Listener {
        fun jobsChanged(started: Job?, ended: Job?)
    }

    val listeners = CopyOnWriteArrayList<Listener>()

    /** ids of the jobs whose window the user sent to the background */
    val background = HashSet<Int>()

    fun begin(job: FileJob) {
        val (verb, past) = when (job) {
            is CopyFileJob -> if (job.sources.all { it.isArchivePath }) "Extracting" to "extracted" else "Copying" to "copied"
            is MoveFileJob -> if (job.target.toString().startsWith(Mod69Bin.root.absolutePath)) "Moving to the recycle bin:" to "moved to the recycle bin" else "Moving" to "moved"
            is DeleteFileJob -> "Deleting" to "deleted"
            is ArchiveFileJob -> "Archiving" to "archived"
            else -> return
        }
        val sources = when (job) {
            is CopyFileJob -> job.sources
            is MoveFileJob -> job.sources
            is DeleteFileJob -> job.paths
            is ArchiveFileJob -> job.sources
            else -> emptyList()
        }
        val target = when (job) {
            is CopyFileJob -> job.target
            is MoveFileJob -> job.target
            is ArchiveFileJob -> job.archive
            else -> null
        }
        val number = synchronized(reserved) { reserved.remove(key(sources)) } ?: nextNumber()
        val j = Job(job.id, number, verb, past, sources, target)
        // a first count of what was marked; the exact numbers follow while the job looks through the folders
        for (s in sources) if (s.isLinuxPath && s.toFile().isDirectory) j.folders++ else j.files++
        byId[job.id] = j
        running.add(j)
        changed(j, null)
    }

    fun scanning(id: Int, folders: Int, entries: Int, size: Long) {
        val j = byId[id] ?: return
        if (entries == 0) return
        j.folders = folders
        j.files = entries - folders
        j.total = size
        j.totalCount = entries
    }

    fun progress(id: Int, totalCount: Int, doneCount: Int, total: Long, done: Long, current: Path) {
        val j = byId[id] ?: return
        j.counting = false
        j.totalCount = totalCount
        j.doneCount = doneCount
        j.total = total
        j.done = done
        j.current = current.fileName?.toString().orEmpty()
        j.mark()
    }

    fun end(job: FileJob, error: Throwable?) {
        val j = byId.remove(job.id) ?: return
        j.finished = System.currentTimeMillis()
        j.cancelled = error is java.io.InterruptedIOException || error is InterruptedException
        if (!j.cancelled) j.problem = error?.let { it.message ?: it.javaClass.simpleName }
        running.remove(j)
        background.remove(j.id)
        changed(null, j)
        if (j.finished - j.started > 2500 || j.problem != null) notifyDone(j)
        main.post { MixToast.show(application, j.summary, long = j.finished - j.started > 2500) }
    }

    private fun changed(a: Job?, b: Job?) {
        main.post { listeners.forEach { it.jobsChanged(a, b) } }
    }

    fun cancel(id: Int) = main.post { FileJobService.cancelJob(id) }

    // ---- notifications

    private const val CHANNEL = "mix_done"
    const val EXTRA_SHOW = "mix69_show_jobs"

    fun openIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 6901,
        Intent(context, FileListActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra(EXTRA_SHOW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Text of the running notification: "339.0 MiB 32%  Pictures" */
    fun line(j: Job): String {
        val p = j.part
        val pct = if (p >= 0) " ${(p * 100).toInt()}%" else ""
        val head = when {
            j.counting -> "Counting…"
            j.byCount -> "${j.doneCount}/${j.totalCount}$pct"
            else -> MixFormat.size(j.done) + pct
        }
        val speed = if (!j.byCount && j.speed > 0) "  ${MixFormat.size(j.speed)}/s" else ""
        return "$head$speed  ${j.current}"
    }

    @Suppress("MissingPermission")
    private fun notifyDone(j: Job) {
        runCatching {
            val nm = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Finished file operations", NotificationManager.IMPORTANCE_LOW))
            }
            val size = if (j.total > 0) "  ${MixFormat.size(j.total)}" else ""
            val details = buildString {
                append("#${j.number}: ${j.summary}$size")
                j.sources.firstOrNull()?.parent?.let { append("\nFrom ").append(it) }
                j.target?.let { append("\nTo ").append(it) }
            }
            nm.notify(
                "mix_done", j.number,
                NotificationCompat.Builder(application, CHANNEL)
                    .setSmallIcon(if (j.problem != null) R.drawable.mix_ic_warning else R.drawable.mix_ic_check)
                    .setColor(mc(C.ACCENT))
                    .setContentTitle(if (j.cancelled) "Operation stopped" else if (j.problem != null) "Operation failed" else "Operation complete")
                    .setContentText("#${j.number}: ${j.summary}$size")
                    .setStyle(NotificationCompat.BigTextStyle().bigText(details))
                    .setAutoCancel(true)
                    .setContentIntent(openIntent(application))
                    .build(),
            )
        }
    }
}

/** "File Operation" window with every running job. */
class MixJobWindow(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val blocks = HashMap<Int, Block>()
    private val window = MixDialog(context, "File Operation", cross = false)
    private val tick = object : Runnable {
        override fun run() {
            refresh()
            if (window.dialog.isShowing) main.postDelayed(this, 400)
        }
    }
    val isShowing get() = window.dialog.isShowing

    init {
        window.dialog.setCanceledOnTouchOutside(false)
        window.button("Abort", keep = true) { MixJobs.running.forEach { MixJobs.cancel(it.id) } }
        window.button("Background") { toBackground() }
        window.onCancel { toBackground() }
        window.dialog.setOnDismissListener { main.removeCallbacks(tick) }
    }

    private fun toBackground() = MixJobs.running.forEach { MixJobs.background.add(it.id) }

    fun show() {
        if (MixJobs.running.isEmpty()) return
        refresh()
        if (MixPrefs.wakeLock) window.dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.show()
        main.postDelayed(tick, 400)
    }

    fun close() = window.dismiss()

    private fun refresh() {
        val jobs = MixJobs.running.toList()
        if (jobs.isEmpty()) {
            window.dismiss()
            return
        }
        for (id in blocks.keys.toList()) if (jobs.none { it.id == id }) window.body.removeView(blocks.remove(id))
        for (j in jobs) blocks.getOrPut(j.id) { Block(context, j).also { window.add(it, top = 4f) } }.update()
    }

    private class Block(context: Context, val job: MixJobs.Job) : LinearLayout(context) {
        private val title = context.mixText("", 13f, mc(C.POPUP_TEXT), true, 2)
        private val time = context.mixText("", 11.5f, mc(C.DIM), true)
        private val file = context.mixText("", 12.5f, mc(C.POPUP_TEXT), true).apply { ellipsize = TextUtils.TruncateAt.START }
        private val pause = context.iconView(R.drawable.mix_ic_pause, mc(C.ACCENT), 21f, 38f)
        private val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(mc(C.ACCENT))
            indeterminateTintList = ColorStateList.valueOf(mc(C.ACCENT))
            progressBackgroundTintList = ColorStateList.valueOf(mc(C.LINE))
        }
        private val sizes = context.mixText("", 11f, mc(C.DIM), true)
        private val speed = context.mixText("", 11f, mc(C.DIM), true)
        private val more = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
        }

        init {
            orientation = VERTICAL
            setPadding(0, dp(4), dp(6), dp(8))
            addView(LinearLayout(context).apply {
                addView(title, lp(0, WRAP, 1f))
                addView(time, lp(WRAP, WRAP).apply { marginStart = dp(10) })
            })
            addView(file, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(pause.apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(MixSkin.mix(mc(C.POPUP_TEXT), mc(C.POPUP), .16f))
                    }
                    contentDescription = "Pause"
                    setOnClickListener {
                        Mod69Pause.toggle(job.id)
                        update()
                    }
                })
                addView(
                    LinearLayout(context).apply {
                        orientation = VERTICAL
                        addView(bar, lp(MATCH, dp(12)))
                        addView(LinearLayout(context).apply {
                            addView(sizes, lp(0, WRAP, 1f))
                            addView(speed)
                        })
                    },
                    lp(0, WRAP, 1f).apply { marginStart = dp(10) },
                )
            }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            val arrow = context.iconView(R.drawable.mix_ic_expand_more, mc(C.ACCENT), 20f)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(34)
                background = pressBg()
                addView(arrow)
                addView(context.mixText("More", 13f, mc(C.POPUP_TEXT), true), lp(WRAP, WRAP).apply { marginStart = dp(4) })
                setOnClickListener {
                    val open = more.visibility != VISIBLE
                    more.visibility = if (open) VISIBLE else GONE
                    arrow.rotation = if (open) 180f else 0f
                }
            }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            fun line(label: String, text: String) {
                more.addView(context.mixText(label, 12.5f, mc(C.POPUP_TEXT), true))
                more.addView(context.mixText(text, 12.5f, mc(C.DIM), true, 0).apply { ellipsize = null }, lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
            }
            job.sources.firstOrNull()?.let { s -> line("From", if (job.sources.size == 1) s.toString() else (s.parent ?: s).toString()) }
            job.target?.let { line("To", it.toString()) }
            addView(more)
        }

        fun update() {
            title.text = "#${job.number}  ${job.title}"
            val left = job.left
            time.text = MixFormat.time(if (left >= 0) left else System.currentTimeMillis() - job.started)
            file.text = if (job.counting) "Counting…" else job.current
            val p = job.part
            bar.isIndeterminate = p < 0 && !job.paused
            if (p >= 0) bar.progress = (p * 1000).toInt()
            sizes.text = if (job.byCount) "${job.doneCount}/${job.totalCount}" else "${MixFormat.size(job.done)}/${MixFormat.size(job.total)}"
            speed.text = when {
                job.paused -> "Paused"
                job.byCount || job.speed <= 0 -> ""
                else -> "${MixFormat.size(job.speed)}/s"
            }
            pause.setImageDrawable(context.mixIcon(if (job.paused) R.drawable.mix_ic_play_arrow else R.drawable.mix_ic_pause, mc(C.ACCENT)))
        }
    }

    companion object {
        @Suppress("unused")
        private val none: View? = null
    }
}
