package me.zhanghai.android.files.mix69

import android.content.ClipData
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.DragEvent
import android.view.View
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.name

/** Hold and move: the marked files follow the finger as a bubble with their number; folders light up under it. */
object MixDrag {
    class State(val paths: List<Path>)

    fun start(view: View, paths: List<Path>): Boolean {
        if (paths.isEmpty()) return false
        view.cancelLongPress()
        view.isPressed = false
        return view.startDragAndDrop(ClipData.newPlainText("files", paths.joinToString("\n")), Bubble(view, paths.size), State(paths), 0)
    }

    private class Bubble(view: View, private val count: Int) : View.DragShadowBuilder(view) {
        private val c: Context = view.context
        private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mc(C.TOAST) }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mc(C.TOAST_TEXT)
            textSize = c.dp(17).toFloat()
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun onProvideShadowMetrics(size: Point, touch: Point) {
            size.set(c.dp(64), c.dp(53))
            // the bubble sits above the finger so that the folder below stays readable
            touch.set(c.dp(32), c.dp(60))
        }

        override fun onDrawShadow(canvas: Canvas) {
            val r = c.dp(15).toFloat()
            canvas.drawRoundRect(RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat()), r, r, back)
            canvas.drawText(if (count > 999) "999+" else count.toString(), canvas.width / 2f, canvas.height / 2f - (text.ascent() + text.descent()) / 2, text)
        }
    }

    /** A row that is used for another file must not stay lit. */
    fun unlight(v: View) = light(v, false)

    /**
     * Files held at the top or bottom edge move the list, faster the closer they are to the edge; held at the left or right
     * edge they open the tab next to this one.
     */
    class Edge(private val area: View, private val pane: (x: Int, y: Int) -> MixPane?, private val tab: (Int) -> Unit) {
        private var on = false
        private var x = 0
        private var y = 0
        private var speed = 0f
        private var rest = 0f
        private var last = 0L
        private var lit: View? = null
        private var side = 0

        fun event(e: DragEvent, rootX: Int, rootY: Int) {
            when (e.action) {
                DragEvent.ACTION_DRAG_LOCATION -> {
                    x = rootX + e.x.toInt()
                    y = rootY + e.y.toInt()
                    move()
                }
                DragEvent.ACTION_DRAG_ENDED, DragEvent.ACTION_DROP, DragEvent.ACTION_DRAG_EXITED -> stop()
            }
        }

        private fun move() {
            val p = IntArray(2)
            area.getLocationOnScreen(p)
            val zone = minOf(area.dp(96), area.height / 4).coerceAtLeast(1)
            val up = p[1] + zone - y
            val down = y - (p[1] + area.height - zone)
            val part = maxOf(up, down).toFloat() / zone
            // pixels per second; over the bars it is as fast as it gets
            val fast = area.dp(150) + area.dp(1900) * part.coerceIn(0f, 1.25f) * part.coerceIn(0f, 1.25f)
            speed = if (part <= 0) 0f else if (up > down) -fast else fast
            if (speed != 0f && !on) {
                on = true
                last = 0
                area.postOnAnimation(step)
            } else if (speed == 0f) {
                on = false
                lit?.let { light(it, false) }
                lit = null
            }
            val s = if (x < p[0] + area.dp(14)) -1 else if (x > p[0] + area.width - area.dp(14)) 1 else 0
            if (s != side) {
                side = s
                area.removeCallbacks(turn)
                if (s != 0) area.postDelayed(turn, 650)
            }
        }

        private val turn = object : Runnable {
            override fun run() {
                if (side == 0) return
                tab(side)
                area.postDelayed(this, 1200)
            }
        }

        private val step = object : Runnable {
            override fun run() {
                if (!on) return
                val now = android.os.SystemClock.uptimeMillis()
                val t = if (last == 0L) 16 else (now - last).coerceAtMost(50)
                last = now
                rest += speed * t / 1000f
                val d = rest.toInt()
                rest -= d
                val p = pane(x, y)
                if (p != null && d != 0 && p.scrollBy(d)) {
                    // the finger may not move: light the folder that came under it
                    val v = p.folderAt(x, y)
                    if (v !== lit) {
                        lit?.let { light(it, false) }
                        v?.let { light(it, true) }
                        lit = v
                    }
                }
                area.postOnAnimation(this)
            }
        }

        fun stop() {
            on = false
            side = 0
            area.removeCallbacks(turn)
            lit?.let { light(it, false) }
            lit = null
        }
    }

    private fun light(v: View, on: Boolean) {
        if (on) {
            if (v.getTag(R.id.mod69_drag_keep) == null) v.setTag(R.id.mod69_drag_keep, arrayOf<Drawable?>(v.background))
            v.background = ColorDrawable(mc(C.SELECT))
        } else {
            @Suppress("UNCHECKED_CAST")
            val kept = v.getTag(R.id.mod69_drag_keep) as? Array<Drawable?> ?: return
            v.background = kept[0]
            v.setTag(R.id.mod69_drag_keep, null)
        }
    }

    /** Lets [view] take dropped files; [folder] is where they go (null = not possible here). */
    fun target(view: View, folder: () -> Path?, highlight: Boolean = true, onDrop: (List<Path>, Path) -> Unit) {
        view.setOnDragListener { v, e ->
            val state = e.localState as? State ?: return@setOnDragListener false
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> folder() != null
                DragEvent.ACTION_DRAG_ENTERED -> {
                    if (highlight && folder().let { it != null && it !in state.paths }) light(v, true)
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                    if (highlight) light(v, false)
                    true
                }
                DragEvent.ACTION_DROP -> {
                    if (highlight) light(v, false)
                    val dir = folder() ?: return@setOnDragListener false
                    if (dir in state.paths || state.paths.all { it.parent == dir }) return@setOnDragListener false
                    onDrop(state.paths, dir)
                    true
                }
                else -> true
            }
        }
    }

    /** The question after dropping: what to do and where to. */
    fun ask(
        context: Context, paths: List<Path>, folder: Path, current: Path?, choose: ((Path) -> Unit) -> Unit,
        run: (what: Int, target: Path, onlyFiles: Boolean) -> Unit,
    ) {
        val n = paths.size
        MixDialog(context, if (n == 1) "Drop One file" else "Drop $n files").apply {
            val what = MixRadioGroup(context, listOf("Copy", "Move", "Archive"), MixPrefs.str("drop_what", "1").toIntOrNull() ?: 1)
            add(what, top = 2f)
            var onlyFiles = false
            check("Only files", false, left = true) { onlyFiles = it }
            text("To", bold = true)
            val places = ArrayList<CharSequence>()
            places.add(folder.name)
            if (current != null && current != folder) places.add("Current folder")
            places.add("New folder")
            places.add("…")
            val where = MixRadioGroup(context, places, 0)
            add(where, top = 2f)
            button("Cancel")
            button("OK") {
                MixPrefs.putStr("drop_what", what.selected.toString())
                when (places[where.selected]) {
                    "Current folder" -> run(what.selected, current!!, onlyFiles)
                    "New folder" -> context.askText("New folder", "Enter The Name", "New folder", "Add") { name ->
                        if (name.isNotBlank()) run(what.selected, folder.resolve(name.trim()), onlyFiles)
                    }
                    "…" -> choose { run(what.selected, it, onlyFiles) }
                    else -> run(what.selected, folder, onlyFiles)
                }
            }
            show()
        }
    }
}
