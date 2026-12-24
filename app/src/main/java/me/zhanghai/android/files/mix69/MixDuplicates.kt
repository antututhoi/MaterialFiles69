package me.zhanghai.android.files.mix69

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java8.nio.file.Paths
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.filelist.supportsThumbnail

/** Tools > Duplicates: the same file more than once, below the open folder. */
object MixDuplicates {
    private class Row(val file: File, val item: FileItem?, val group: Int) {
        var on = false
    }

    fun find(s: MixFragment, dir: File) {
        val c = s.ctx
        var stop = false
        MixDialog(c, "Duplicates").apply {
            val t = text("Looking…")
            text(dir.path, mc(C.DIM), 11.5f)
            button("Cancel") { stop = true }
            onCancel { stop = true }
            show()
            MixStat.load({ search(dir, { stop }) { msg -> MixStat.ui { t.text = msg } } }) { groups ->
                dismiss()
                if (stop) return@load
                if (groups.isNullOrEmpty()) s.say("No duplicates in here") else result(s, dir, groups)
            }
        }
    }

    private fun search(dir: File, stop: () -> Boolean, tell: (String) -> Unit): List<List<Row>> {
        val sizes = HashMap<Long, ArrayList<File>>()
        var n = 0
        var last = 0L
        fun tick(m: () -> String) {
            val now = System.currentTimeMillis()
            if (now - last > 200) {
                last = now
                tell(m())
            }
        }
        dir.walkTopDown().onEnter { !stop() && !File(it, ".nosearch").exists() }.forEach { f ->
            if (stop()) return emptyList()
            if (f.isFile && f.length() > 0) {
                sizes.getOrPut(f.length()) { ArrayList(1) }.add(f)
                n++
                tick { "$n files" }
            }
        }
        val same = sizes.filter { it.value.size > 1 }
        val total = same.values.sumOf { it.size }
        var done = 0
        val out = ArrayList<List<Row>>()
        for ((size, l) in same.entries.sortedByDescending { it.key * (it.value.size - 1) }) {
            // quick look at the start and the end first, then the whole file
            for (g in l.groupBy { hash(it, size, false) }.filter { it.key != null && it.value.size > 1 }.values) {
                for (h in (if (size <= 2 * PART) mapOf("" to g) else g.groupBy { if (stop()) null else hash(it, size, true) }).filter { it.key != null && it.value.size > 1 }.values) {
                    val i = out.size
                    out += h.sortedBy { it.lastModified() }.map { f -> Row(f, runCatching { Paths.get(f.path).loadFileItem() }.getOrNull(), i) }
                }
            }
            done += l.size
            tick { "Comparing $done of $total" }
            if (stop()) return emptyList()
        }
        return out
    }

    private const val PART = 65536L
    private fun hash(f: File, size: Long, full: Boolean): String? = runCatching {
        val m = MessageDigest.getInstance("MD5")
        RandomAccessFile(f, "r").use { r ->
            val b = ByteArray(PART.toInt())
            if (full) while (true) {
                val n = r.read(b)
                if (n < 0) break
                m.update(b, 0, n)
            } else {
                var n = r.read(b)
                if (n > 0) m.update(b, 0, n)
                if (size > PART) {
                    r.seek(maxOf(PART, size - PART))
                    n = r.read(b)
                    if (n > 0) m.update(b, 0, n)
                }
            }
        }
        m.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun result(s: MixFragment, dir: File, groups: List<List<Row>>) {
        val c = s.ctx
        val rows = ArrayList<Row>(groups.flatten())
        MixDialog(c, "Duplicates", wide = true).apply {
            val info = text("", mc(C.DIM), 11.5f, top = 0f)
            fun update() {
                val on = rows.filter { it.on }
                info.text = "${groups.size} groups, ${MixFormat.size(groups.sumOf { g -> g.drop(1).sumOf { it.file.length() } })} could be freed\nMarked: ${on.size} (${MixFormat.size(on.sumOf { it.file.length() })})"
            }
            class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)

            val rv = RecyclerView(c).apply {
                layoutManager = LinearLayoutManager(c)
                overScrollMode = View.OVER_SCROLL_NEVER
                itemAnimator = null
            }
            rv.adapter = object : RecyclerView.Adapter<H>() {
                override fun getItemCount() = rows.size
                override fun onCreateViewHolder(parent: ViewGroup, type: Int) = H(LinearLayout(c).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) })
                override fun onBindViewHolder(h: H, i: Int) {
                    val x = rows[i]
                    h.row.removeAllViews()
                    h.row.gravity = Gravity.CENTER_VERTICAL
                    h.row.setPadding(0, c.dp(4), 0, c.dp(4))
                    h.row.background = pressBg(normal = android.graphics.drawable.ColorDrawable(if (x.group % 2 == 0) 0 else mc(C.SECTION)))
                    h.row.addView(c.iconView(if (x.on) R.drawable.mix_ic_check_box else R.drawable.mix_ic_check_box_outline_blank, mc(C.ACCENT), 21f, 34f))
                    h.row.addView(ImageView(c).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        val f = x.item
                        if (f != null) {
                            setImageDrawable(MixIcons.of(c, f))
                            if (f.supportsThumbnail) load(f.path to f.attributes) { size(128, 128); crossfade(false) }
                        }
                    }, lp(c.dp(38), c.dp(38)))
                    h.row.addView(LinearLayout(c).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(c.mixText(x.file.name, 12.5f, mc(C.POPUP_TEXT), true).apply { ellipsize = TextUtils.TruncateAt.MIDDLE })
                        addView(c.mixText(x.file.parent.orEmpty().removePrefix(dir.path).ifEmpty { "/" }, 10.5f, mc(C.DIM)).apply { ellipsize = TextUtils.TruncateAt.START })
                        addView(c.mixText("${MixFormat.size(x.file.length())} | ${MixFormat.date(x.file.lastModified())}", 10.5f, mc(C.DIM)))
                    }, lp(0, WRAP, 1f).apply { marginStart = c.dp(10) })
                    h.row.setOnClickListener {
                        x.on = !x.on
                        notifyItemChanged(h.bindingAdapterPosition)
                        update()
                    }
                    h.row.setOnLongClickListener {
                        x.item?.let { MixOps.openWith(s, it) }
                        true
                    }
                }
            }
            (scroll.layoutParams as LinearLayout.LayoutParams).apply { height = WRAP; weight = 0f }
            (scroll.parent as LinearLayout).addView(rv, 2, lp(MATCH, (c.resources.displayMetrics.heightPixels * .55f).toInt()).apply { topMargin = c.dp(6) })
            update()
            lateinit var markButton: View
            markButton = button("Mark…", keep = true) {
                fun keep(k: (List<Row>) -> Row) {
                    for (g in groups) {
                        val stay = k(g)
                        g.forEach { it.on = it !== stay }
                    }
                    rv.adapter!!.notifyDataSetChanged()
                    update()
                }
                MixPopup.show(markButton, listOf(
                    MixItem("All but the oldest") { keep { g -> g.minBy { it.file.lastModified() } } },
                    MixItem("All but the newest") { keep { g -> g.maxBy { it.file.lastModified() } } },
                    MixItem("All but the shortest path") { keep { g -> g.minBy { it.file.path.length } } },
                    MixItem("None") { rows.forEach { it.on = false }; rv.adapter!!.notifyDataSetChanged(); update() },
                ))
            }
            button("Delete", keep = true) {
                val on = rows.filter { it.on }
                when {
                    on.isEmpty() -> s.say("Mark files first")
                    groups.any { g -> g.all { it.on } } -> c.ask("Every copy is marked", "In at least one group all copies are marked. Nothing of those files would be left.", "Delete anyway") { delete(s, on); dismiss() }
                    else -> {
                        delete(s, on)
                        dismiss()
                    }
                }
            }
            show()
        }
    }

    private fun delete(s: MixFragment, on: List<Row>) = MixWindows.delete(s.ctx, on.mapNotNull { it.item }) { }
}
