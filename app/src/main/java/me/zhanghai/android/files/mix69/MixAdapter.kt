package me.zhanghai.android.files.mix69

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import coil.size.Precision
import coil.size.Scale
import java8.nio.file.Path
import java.io.File
import java.util.Locale
import kotlin.math.abs
import me.zhanghai.android.fastscroll.PopupTextProvider
import me.zhanghai.android.files.R
import me.zhanghai.android.files.coil.AppIconPackageName
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.file.isVideo
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.filelist.appDirectoryPackageName
import me.zhanghai.android.files.filelist.extension
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.supportsThumbnail
import me.zhanghai.android.files.mod69.Mod69Look
import me.zhanghai.android.files.provider.common.isEncrypted
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** The file list of the MiXplorer-style screen. */
class MixAdapter(private val host: Host) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), PopupTextProvider {
    interface Host {
        val selecting: Boolean
        fun open(file: FileItem)
        fun toggle(file: FileItem)
        fun canSelect(file: FileItem): Boolean
        fun dropOn(paths: List<Path>, folder: Path)
    }

    class Head(val title: String, val count: Int)

    private var files: List<FileItem> = emptyList()
    private var rows: List<Any> = emptyList()
    private val selected = HashSet<Path>()
    private val positions = HashMap<Path, Int>()

    var place = MixPlace.HOME
    var mode = MixMode.DETAILED
    var order = MixOrder.NAME_UP

    /** results of a search or a category: rows show where the file is */
    var showsPlaces = false

    /** the folder we just came back from */
    var cameFrom: Path? = null

    private val bookmarks: Set<Path>
        get() = me.zhanghai.android.files.settings.Settings.BOOKMARK_DIRECTORIES.value.orEmpty().mapTo(HashSet()) { it.path }

    /** "Load thumbnails while scrolling" is off and the list is flying past */
    var pauseThumbs = false

    fun refreshVisible(from: Int, to: Int) {
        if (from in 0..to) notifyItemRangeChanged(from, to - from + 1, LOOK)
    }

    /** Sizes changed: every row is laid out again, but keeps its picture. */
    fun refreshAll() = notifyItemRangeChanged(0, itemCount, LOOK)

    /** pixels of the small pictures: more when there are only one or two columns */
    var px = 256

    /** where the files are: decides about ".nothumbnail" */
    private var noThumbs = false

    val items: List<FileItem> get() = rows.filterIsInstance<FileItem>()
    val fileCount: Int get() = files.size
    fun at(position: Int): Any? = rows.getOrNull(position)
    fun position(path: Path): Int = positions[path] ?: -1

    /** [same] = the folder is the same as before (only changed rows move). */
    fun submit(list: List<FileItem>, same: Boolean) {
        files = list
        rebuild(same)
    }

    fun rebuild(same: Boolean = false) {
        val sorted = files.sortedWith(MixStore.comparator(order))
        val sections = MixPrefs.sections || (MixPlace.category(place) != null && (order == MixOrder.DATE_DOWN || order == MixOrder.DATE_UP))
        val new: List<Any> = if (!sections) sorted else {
            val out = ArrayList<Any>()
            val now = System.currentTimeMillis()
            var i = 0
            while (i < sorted.size) {
                val t = MixStore.section(sorted[i], order, now)
                var j = i
                while (j < sorted.size && MixStore.section(sorted[j], order, now) == t) j++
                out.add(Head(t, j - i))
                for (k in i until j) out.add(sorted[k])
                i = j
            }
            out
        }
        noThumbs = place.startsWith("/") && File(place, ".nothumbnail").exists()
        val old = rows
        rows = new
        positions.clear()
        new.forEachIndexed { i, r -> if (r is FileItem) positions[r.path] = i }
        if (same && old.isNotEmpty() && old.size < 3000 && new.size < 3000) {
            DiffUtil.calculateDiff(Diff(old, new), old.size < 800).dispatchUpdatesTo(this)
        } else {
            notifyDataSetChanged()
        }
    }

    private class Diff(val a: List<Any>, val b: List<Any>) : DiffUtil.Callback() {
        override fun getOldListSize() = a.size
        override fun getNewListSize() = b.size
        override fun areItemsTheSame(i: Int, j: Int): Boolean {
            val x = a[i]
            val y = b[j]
            return if (x is FileItem && y is FileItem) x.path == y.path else x is Head && y is Head && x.title == y.title
        }

        override fun areContentsTheSame(i: Int, j: Int): Boolean {
            val x = a[i]
            val y = b[j]
            return if (x is FileItem) x == y else (x as Head).count == (y as Head).count
        }
    }

    fun setSelected(paths: Collection<Path>) {
        val new = HashSet(paths)
        val changed = (selected - new) + (new - selected)
        selected.clear()
        selected.addAll(new)
        if (changed.size > 60) notifyItemRangeChanged(0, itemCount, SELECTION)
        else for (p in changed) positions[p]?.let { notifyItemChanged(it, SELECTION) }
    }

    override fun getItemCount() = rows.size
    override fun getItemViewType(position: Int) = if (rows[position] is Head) 1 else 0

    class FileHolder(val row: MixRow) : RecyclerView.ViewHolder(row) {
        var file: FileItem? = null
    }

    private class HeadHolder(val head: MixHead) : RecyclerView.ViewHolder(head)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType == 1) {
            return HeadHolder(MixHead(parent.context).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) })
        }
        val row = MixRow(parent.context).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) }
        val h = FileHolder(row)
        touches(h)
        return h
    }

    /** Tap opens (or marks while marking), a tap on the picture marks, holding marks and then drags. */
    @Suppress("ClickableViewAccessibility")
    private fun touches(h: FileHolder) {
        val row = h.row
        val slop = ViewConfiguration.get(row.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var armed = false
        var onIcon = false
        row.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    armed = false
                    onIcon = row.mode != MixMode.GRID && row.mode != MixMode.GALLERY && e.x < row.name.left
                }
                MotionEvent.ACTION_MOVE -> if (armed && (abs(e.x - downX) > slop || abs(e.y - downY) > slop)) {
                    armed = false
                    if (MixPrefs.dragDrop && selected.isNotEmpty()) {
                        MixDrag.start(v, selected.toList())
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (armed) v.parent?.requestDisallowInterceptTouchEvent(false)
                    armed = false
                }
            }
            false
        }
        row.setOnClickListener {
            val f = h.file ?: return@setOnClickListener
            if (host.selecting || (onIcon && MixPrefs.selectByIcon && host.canSelect(f))) host.toggle(f) else host.open(f)
        }
        row.setOnLongClickListener {
            val f = h.file ?: return@setOnLongClickListener false
            if (!host.canSelect(f)) return@setOnLongClickListener true
            if (f.path !in selected) host.toggle(f)
            armed = true
            it.parent?.requestDisallowInterceptTouchEvent(true)
            true
        }
        MixDrag.target(row, { h.file?.takeIf { it.attributes.isDirectory }?.path }) { paths, dir -> host.dropOn(paths, dir) }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: List<Any>) {
        val item = rows[position]
        if (holder is HeadHolder) {
            item as Head
            holder.head.title.text = item.title.uppercase()
            holder.head.count.text = item.count.toString()
            return
        }
        holder as FileHolder
        item as FileItem
        val row = holder.row
        holder.file = item
        val sel = item.path in selected
        if (payloads.isEmpty()) MixDrag.unlight(row)
        if (payloads.isEmpty() || payloads.any { it !== SELECTION }) fill(row, item)
        row.isSelected = sel
        colours(row, item, sel)
    }

    private fun colours(row: MixRow, f: FileItem, sel: Boolean) {
        val hidden = f.isHidden
        val gallery = row.mode == MixMode.GALLERY
        val back = !sel && MixPrefs.highlightVisited && f.path == cameFrom
        row.name.setTextColor(
            when {
                gallery -> 0xFFFFFFFF.toInt()
                sel -> mc(C.SELECT_TEXT)
                back -> mc(C.ACCENT)
                else -> MixIcons.faded(mc(C.TEXT), hidden)
            }
        )
        val flagged = f.attributes.isDirectory && f.path in bookmarks
        row.flag.visibility = if (flagged) View.VISIBLE else View.GONE
        if (flagged) row.flag.setImageDrawable(row.context.mixIcon(R.drawable.mix_ic_bookmark, if (MixSkin.current.tiles) 0xFFE09A20.toInt() else mc(C.TEXT)))
        val dim = if (sel) mc(C.SELECT_TEXT) else MixIcons.faded(mc(C.DIM), hidden)
        row.detail.setTextColor(dim)
        row.side.setTextColor(dim)
        row.middle.setTextColor(dim)
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is FileHolder) {
            holder.file = null
            // the picture stays: when the same file comes back it is there at once
            holder.row.want = null
            holder.row.folderWant = null
            holder.row.thumb.dispose()
        }
    }

    private fun fill(row: MixRow, f: FileItem) {
        row.applyMode(mode)
        val dir = f.attributes.isDirectory
        row.name.text = Mod69Look.displayName(f.name, dir)
        row.contentDescription = f.name
        val time = f.attributes.lastModifiedTime().toMillis()
        val date = if (mode == MixMode.DETAILED || mode == MixMode.WRAPPED) MixFormat.date(time) else MixFormat.dateShort(time)
        // ---- picture: the old one stays until a new one is there, but only for the same file
        val me = MixPlace.of(f.path)
        val same = row.shown == me && row.shownMode == mode
        row.icon.setImageDrawable(MixIcons.of(row.context, f))
        if (!same) {
            row.want = null
            row.plain()
        }
        row.shown = me
        row.shownMode = mode
        row.play.visibility = View.GONE
        row.smallBadge = if (dir) mode == MixMode.GALLERY else f.mimeType.isVideo
        val link = f.attributesNoFollowLinks.isSymbolicLink
        val locked = f.attributesNoFollowLinks.isEncrypted()
        row.mark.visibility = if (link || locked) View.VISIBLE else View.GONE
        if (link || locked) {
            row.mark.setImageDrawable(row.context.mixIcon(if (locked) R.drawable.mix_ic_lock else R.drawable.mix_ic_reply, mc(C.ACCENT)))
        }
        if (dir) {
            folder(row, f, date)
            return
        }
        row.folderWant = null
        // ---- a file
        val size = MixFormat.size(f.attributes.size())
        fun lines(more: String?) {
            // what is known about the file goes between the place and the date
            val t = listOfNotNull(if (showsPlaces && mode == MixMode.DETAILED) folderOf(f) else null, more?.ifEmpty { null }, if (mode == MixMode.WRAPPED) "$date | $size" else date)
            row.detail.isSingleLine = false
            row.detail.maxLines = 5
            row.detail.text = t.joinToString("\n")
        }
        row.setTag(R.id.mix_tag, f)
        if (mode == MixMode.DETAILED || mode == MixMode.WRAPPED) {
            val known = MixMore.cached(f)
            lines(known)
            if (known == null) MixMore.load(f) { if (row.getTag(R.id.mix_tag) === f) lines(it) }
        }
        when (mode) {
            MixMode.DETAILED -> row.side.text = size
            MixMode.COMPACT -> row.side.text = size
            MixMode.COLUMNED -> {
                row.middle.text = date
                row.side.text = size
            }
            else -> {}
        }
        if (!MixPrefs.showThumbs || noThumbs || mode == MixMode.MINIMAL || !f.supportsThumbnail) {
            row.want = null
            row.plain()
            return
        }
        val apk = f.mimeType.isApk
        val key = MixThumbs.key(f.path, time, px)
        val now = MixThumbs.cached(key)
        row.want = key
        when {
            now != null -> picture(row, f, key, now, apk)
            MixThumbs.hasFailed(key) -> row.plain()
            pauseThumbs -> {}
            else -> MixThumbs.load(key, px, !f.path.isLinuxPath, { row.want == key }, { f.path to f.attributes }) {
                if (row.want == key) if (it != null) picture(row, f, key, it, apk) else row.plain()
            }
        }
    }

    private fun picture(row: MixRow, f: FileItem, key: String, t: MixThumbs.Thumb, whole: Boolean) {
        val v = row.thumb
        v.scaleType = if (MixPrefs.cropThumbs && !whole) android.widget.ImageView.ScaleType.CENTER_CROP else android.widget.ImageView.ScaleType.FIT_CENTER
        if (row.pictureKey == key && v.drawable != null) {
            // already there (and a GIF goes on moving)
        } else {
            v.dispose()
            v.setImageBitmap(t.bitmap)
            row.pictureKey = key
            if (t.animated && MixPrefs.sp.getBoolean("mod69_animated_thumbnails", true)) {
                val still = v.drawable
                v.load(f.path to f.attributes) {
                    size(px, px)
                    scale(Scale.FILL)
                    precision(Precision.INEXACT)
                    crossfade(false)
                    placeholder(still)
                    error(still)
                }
            }
        }
        v.visibility = View.VISIBLE
        row.icon.visibility = View.INVISIBLE
        if (f.mimeType.isVideo) {
            row.badge.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            row.badge.setImageDrawable(row.context.mixIcon(R.drawable.mix_ic_videocam, if (MixSkin.current.tiles) 0xFFE25353.toInt() else mc(C.ACCENT)))
            row.badge.visibility = View.VISIBLE
        }
    }

    private fun folderOf(f: FileItem): String {
        val parent = f.path.parent ?: return ""
        val root = MixStorage.rootOf(parent) ?: return parent.toString()
        val rest = parent.toString().removePrefix(root.first.toString()).trim('/')
        return if (rest.isEmpty()) root.second else root.second + "/" + rest
    }

    private fun folder(row: MixRow, f: FileItem, date: String) {
        val info = MixFolder.cached(f)
        folderText(row, f, date, info)
        folderBadge(row, f, info)
        row.setTag(R.id.mix_tag, f)
        if (MixFolder.isFresh(info) || (pauseThumbs && !f.path.isLinuxPath)) {
            row.folderWant = null
            return
        }
        val me = row.shown
        row.folderWant = me
        MixFolder.load(f, { row.folderWant == me }) {
            if (row.getTag(R.id.mix_tag) === f && row.shown == me) {
                folderText(row, f, date, it)
                folderBadge(row, f, it)
            }
        }
    }

    private fun folderText(row: MixRow, f: FileItem, date: String, info: MixFolder.Info?) {
        val count = if (info == null || info.count < 0) "<dir>" else "(${info.count})"
        val more = if (info != null && info.files > 0) "${MixFormat.size(info.size)} | ${info.files}" else null
        when (mode) {
            MixMode.DETAILED -> {
                row.detail.maxLines = if (showsPlaces) 2 else 1
                row.detail.isSingleLine = !showsPlaces
                val t = if (more != null) "$date | $more" else date
                row.detail.text = if (showsPlaces) folderOf(f) + "\n" + t else t
                row.side.text = count
            }
            MixMode.COMPACT -> row.side.text = count
            MixMode.COLUMNED -> {
                row.middle.text = date
                row.side.text = count
            }
            MixMode.WRAPPED -> row.detail.text = "$date | $count"
            else -> {}
        }
    }

    private fun folderBadge(row: MixRow, f: FileItem, info: MixFolder.Info?) {
        val pkg = f.appDirectoryPackageName ?: info?.app
        val preview = info?.preview?.takeIf { MixPrefs.showThumbs && MixPrefs.folderPreview }
        when {
            mode == MixMode.MINIMAL -> row.plain()
            pkg != null -> {
                row.want = null
                if (row.pictureKey == pkg) return
                row.plain()
                row.pictureKey = pkg
                row.badge.visibility = View.VISIBLE
                row.badge.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                row.badge.load(AppIconPackageName(pkg))
            }
            preview != null -> cover(row, f, info, preview)
            // not known yet: what was there stays
            info == null && row.pictureKey != null -> {}
            else -> {
                row.want = null
                row.plain()
                sign(row, f, info)
            }
        }
    }

    /** the little symbol at the corner: music, pictures ... */
    private fun sign(row: MixRow, f: FileItem, info: MixFolder.Info?) {
        val symbol = MixFolder.symbol(f, info)
        if (symbol == 0) {
            row.badge.visibility = View.GONE
            return
        }
        row.badge.visibility = View.VISIBLE
        row.badge.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        row.badge.setImageDrawable(row.context.mixIcon(symbol, if (MixSkin.current.tiles) 0xFFE25353.toInt() else mc(C.ACCENT)))
    }

    /** A picture from inside the folder: over the whole tile in Gallery, small at the corner of the folder symbol elsewhere. */
    private fun cover(row: MixRow, f: FileItem, info: MixFolder.Info, preview: String) {
        val key = "$COVER$preview|${f.attributes.lastModifiedTime().toMillis()}|$px"
        val big = mode == MixMode.GALLERY
        val apk = preview.endsWith(".apk", true)
        fun show(t: MixThumbs.Thumb?) {
            if (t == null) {
                row.plain()
                sign(row, f, info)
                return
            }
            val v = if (big) row.thumb else row.badge
            v.scaleType = if (apk) android.widget.ImageView.ScaleType.FIT_CENTER else android.widget.ImageView.ScaleType.CENTER_CROP
            if (row.pictureKey != key || v.drawable == null) {
                v.dispose()
                v.setImageBitmap(t.bitmap)
                row.pictureKey = key
            }
            v.visibility = View.VISIBLE
            if (big) {
                row.icon.visibility = View.INVISIBLE
                sign(row, f, info)
            }
        }
        row.want = key
        val now = MixThumbs.cached(key)
        when {
            now != null || MixThumbs.hasFailed(key) -> show(now)
            else -> {
                if (row.pictureKey == null) sign(row, f, info)
                if (pauseThumbs) return
                MixThumbs.load(key, px, !f.path.isLinuxPath, { row.want == key }, {
                    MixPlace.path(preview)?.loadFileItem()?.takeIf { it.supportsThumbnail }?.let { it.path to it.attributes }
                }) { if (row.want == key) show(it) }
            }
        }
    }

    /** letters shown next to the fast scroll handle */
    override fun getPopupText(view: View, position: Int): CharSequence {
        val f = (rows.getOrNull(position) as? FileItem) ?: (rows.getOrNull(position) as? Head)?.let { return it.title } ?: return ""
        return when (order) {
            MixOrder.SIZE_UP, MixOrder.SIZE_DOWN -> if (f.attributes.isDirectory) "<dir>" else MixFormat.size(f.attributes.size())
            MixOrder.DATE_UP, MixOrder.DATE_DOWN -> MixFormat.dateShort(f.attributes.lastModifiedTime().toMillis())
            MixOrder.TYPE_UP, MixOrder.TYPE_DOWN -> f.extension.uppercase(Locale.getDefault()).ifEmpty { f.name.take(1) }
            else -> f.name.take(1).uppercase(Locale.getDefault())
        }
    }

    companion object {
        private val SELECTION = Any()

        /** payload: draw the row again, but in the same view */
        val LOOK = Any()
        private const val COVER = "cover|"
    }
}
