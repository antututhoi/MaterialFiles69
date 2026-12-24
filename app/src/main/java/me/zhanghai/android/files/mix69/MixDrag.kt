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
