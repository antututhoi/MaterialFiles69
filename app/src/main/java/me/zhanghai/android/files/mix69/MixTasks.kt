package me.zhanghai.android.files.mix69

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import java8.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.mod69.Mod69Undo

/** Copy / Move put the files on a list; the clipboard button then does it in the folder that is open. */
object MixTasks {
    class Task(val number: Int, val move: Boolean, files: List<FileItem>) {
        val files = ArrayList(files)
        var expanded = false
        val what: String get() = MixFormat.count(files.count { it.attributes.isDirectory }, files.count { !it.attributes.isDirectory })
    }

    val list = CopyOnWriteArrayList<Task>()
    val listeners = CopyOnWriteArrayList<() -> Unit>()
    private fun changed() = listeners.forEach { it() }

    fun add(move: Boolean, files: List<FileItem>) {
        if (files.isEmpty()) return
        val same = if (MixPrefs.mergeTasks) list.lastOrNull { it.move == move } else null
        if (same != null) {
            same.files.addAll(files.filter { f -> same.files.none { it.path == f.path } })
        } else {
            list.add(Task(MixJobs.nextNumber(), move, files))
        }
        changed()
    }

    fun remove(t: Task) {
        list.remove(t)
        changed()
    }

    fun clear() {
        list.clear()
        changed()
    }

    fun run(t: Task, target: Path, context: Context) {
        run(t.files.map { it.path }, t.move, target, context, t.number)
        remove(t)
    }

    fun run(paths: List<Path>, move: Boolean, target: Path, context: Context, number: Int = 0) {
        val sources = paths.sortedBy { it.toUri() }
        if (number != 0) MixJobs.reserve(sources, number)
        if (move) {
            FileJobService.move(sources, target, context)
            if (MixPrefs.undo) Mod69Undo.move(sources, target)
        } else {
            FileJobService.copy(sources, target, context)
        }
    }

    /** The list above the clipboard button. */
    fun popup(anchor: View, current: Path?, showJobs: () -> Unit) {
        val context = anchor.context
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun again() = anchor.post { popup(anchor, current, showJobs) }
        for (j in MixJobs.running) {
            val p = j.part
            box.addView(entry(context, j.verb.uppercase(), j.what, "#${j.number}  RUNNING" + if (p >= 0) "  ${(p * 100).toInt()}%" else "", "Tap to see it", { MixJobs.cancel(j.id) }) {
                MixPopup.close()
                showJobs()
            })
        }
        for (t in list) {
            val v = entry(context, if (t.move) "MOVE" else "COPY", t.what, "#${t.number}  NOT STARTED", "Long press to expand/collapse", {
                remove(t)
                MixPopup.close()
                if (list.isNotEmpty()) again()
            }) {
                MixPopup.close()
                if (current == null) context.say("Open a folder first") else run(t, current, context)
            }
            v.setOnLongClickListener {
                t.expanded = !t.expanded
                MixPopup.close()
                again()
                true
            }
            box.addView(v)
            if (t.expanded) t.files.take(60).forEach { box.addView(file(context, it)) }
        }
        val items = if (list.isEmpty()) emptyList() else listOf(MixItem("CLEAR", center = true) { clear() })
        MixPopup.show(anchor, items, box, true)
    }

    private fun entry(context: Context, verb: String, what: String, state: String, hint: String, onCross: () -> Unit, onClick: () -> Unit): View = with(context) {
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(6), dp(8), dp(6))
            background = pressBg()
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(LinearLayout(context).apply {
                        gravity = Gravity.BOTTOM
                        addView(mixText(verb, 13.5f, mc(C.POPUP_TEXT), true))
                        addView(mixText(what, 11.5f, mc(C.POPUP_TEXT), true), lp(WRAP, WRAP).apply { marginStart = dp(9) })
                    })
                    addView(mixText(state, 13f, mc(C.DIM), true))
                    addView(mixText(hint, 11f, mc(C.DIM), true))
                },
                lp(0, WRAP, 1f).apply { width = dp(230) },
            )
            addView(iconView(R.drawable.mix_ic_close, mc(C.ACCENT), 19f, 40f).apply {
                contentDescription = "Remove"
                background = pressBg()
                setOnClickListener { onCross() }
            })
            setOnClickListener { onClick() }
        }
    }

    private fun file(context: Context, f: FileItem): View = with(context) {
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(5), dp(12), dp(5))
            addView(ImageView(context).apply { setImageDrawable(MixIcons.of(context, f)) }, lp(dp(25), dp(25)))
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(mixText(f.name, 12.5f, mc(C.POPUP_TEXT), true).apply { ellipsize = TextUtils.TruncateAt.MIDDLE })
                    addView(mixText(f.path.parent?.toString().orEmpty(), 10.5f, mc(C.DIM)).apply { ellipsize = TextUtils.TruncateAt.START })
                },
                lp(WRAP, WRAP).apply { marginStart = dp(12) },
            )
        }
    }
}
