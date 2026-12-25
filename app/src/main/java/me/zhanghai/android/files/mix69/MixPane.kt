package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.Observer
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java8.nio.file.Path
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success
import me.zhanghai.android.files.util.valueCompat

/** What one tab shows: the file list, the Home page or the page with apps. */
class MixPane(private val screen: MixFragment, val tab: MixTab) : MixAdapter.Host {
    private val context: Context = screen.requireContext()
    private val main = Handler(Looper.getMainLooper())

    val list = RecyclerView(context)
    private val layout = GridLayoutManager(context, 1)
    val adapter = MixAdapter(this)
    private val refresh = SwipeRefreshLayout(context)
    private val emptyIcon = context.iconView(R.drawable.mix_ic_radio_button_unchecked, mc(C.DIM), 62f)
    private val emptyText: TextView = context.mixText("", 13f, mc(C.DIM), true, 6).apply { gravity = Gravity.CENTER }
    private val empty = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        visibility = View.GONE
    }
    private val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        isIndeterminate = true
        indeterminateTintList = ColorStateList.valueOf(mc(C.ACCENT))
        visibility = View.GONE
    }
    private var page: MixPage? = null
    private val pageHolder = FrameLayout(context)
    val view: FrameLayout

    /** everything that was loaded, before hidden files and filters are taken out */
    var files: List<FileItem>? = null
        private set
    var loading = false
        private set
    var error: String? = null
        private set

    /** a line at the left edge: this is the right one of two panels */
    var divider = false
        set(v) {
            if (field == v) return
            field = v
            view.invalidate()
        }
    private val dividerPaint = android.graphics.Paint().apply { color = MixSkin.mix(mc(C.ACCENT), mc(C.BG), .55f) }

    /** which place [files] belong to */
    private var filesOf = ""
    private var restored = false

    /** "Refresh": the folders on screen count again when the list is back */
    private var askAgain = false
    private val clearLater = Runnable {
        adapter.submit(emptyList(), false)
        bar.visibility = View.VISIBLE
    }
    private val observer = Observer<Stateful<List<FileItem>>> { onList(it) }

    /** second line of the title for Home / Apps */
    val pageSummary: String? get() = page?.summary

    /** shown files */
    val shown: List<FileItem> get() = page?.files ?: adapter.items

    init {
        list.apply {
            layoutManager = layout
            adapter = this@MixPane.adapter
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setHasFixedSize(true)
            if (!MixPrefs.animations) itemAnimator = null
        }
        layout.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (adapter.at(position) is MixAdapter.Head) layout.spanCount else 1
        }
        list.itemAnimator?.apply {
            changeDuration = 0
            // a changed row is drawn again in place; swapping two views made the pictures blink
            (this as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
            moveDuration = 120
            addDuration = 90
            removeDuration = 90
        }
        refresh.apply {
            addView(list)
            setColorSchemeColors(mc(C.TOAST_TEXT))
            setProgressBackgroundColorSchemeColor(mc(C.TOAST))
            setOnRefreshListener {
                isRefreshing = false
                if (MixPrefs.pullHidden) screen.toggleHidden() else reload()
            }
            isEnabled = MixPrefs.pullRefresh || MixPrefs.pullHidden
        }
        emptyIcon.setImageDrawable(GradientDrawable().apply {
            cornerRadius = context.dp(15).toFloat()
            setStroke(context.dp(6), MixSkin.mix(mc(C.DIM), mc(C.BG), .45f))
            setSize(context.dp(60), context.dp(60))
        })
        empty.addView(emptyIcon)
        empty.addView(emptyText, lp(WRAP, WRAP).apply { topMargin = context.dp(12); marginStart = context.dp(30); marginEnd = context.dp(30) })
        view = object : FrameLayout(context) {
            override fun dispatchDraw(canvas: android.graphics.Canvas) {
                super.dispatchDraw(canvas)
                if (divider) canvas.drawRect(0f, 0f, context.dp(2).toFloat(), height.toFloat(), dividerPaint)
            }
        }.apply {
            setBackgroundColor(mc(C.BG))
            addView(refresh, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(empty, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(pageHolder, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(bar, FrameLayout.LayoutParams(MATCH, context.dp(10), Gravity.TOP).apply { topMargin = -context.dp(3) })
        }
        empty.isClickable = false
        FastScrollerBuilder(list).setThumbDrawable(thumb()).setTrackDrawable(GradientDrawable().apply { setSize(context.dp(5), 0); setColor(0) })
            .setPopupStyle { p ->
                p.setTextColor(mc(C.TOAST_TEXT))
                p.textSize = 17f
                p.background = GradientDrawable().apply { setColor(mc(C.TOAST)); cornerRadius = context.dp(14).toFloat() }
                p.setPadding(context.dp(14), context.dp(8), context.dp(14), context.dp(8))
                (p.layoutParams as FrameLayout.LayoutParams).apply {
                    gravity = Gravity.TOP or Gravity.END
                    marginEnd = context.dp(26)
                }
            }.build()
        pinch()
        MixDrag.target(list, { MixPlace.path(tab.place) }, highlight = false) { paths, dir -> dropOn(paths, dir) }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (MixPrefs.hideBars) screen.onScrolled(dy)
            }

            override fun onScrollStateChanged(rv: RecyclerView, state: Int) {
                if (!MixPrefs.thumbsWhileScrolling) {
                    val moving = state == RecyclerView.SCROLL_STATE_SETTLING
                    if (adapter.pauseThumbs != moving) {
                        adapter.pauseThumbs = moving
                        if (!moving) adapter.refreshVisible(layout.findFirstVisibleItemPosition(), layout.findLastVisibleItemPosition())
                    }
                }
            }
        })
        view.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) main.post { spans() } }
        tab.source.observe(screen.viewLifecycleOwner, observer)
        load()
    }

    private fun thumb() = GradientDrawable().apply {
        setSize(context.dp(5), context.dp(52))
        setColor(mc(C.ACCENT))
        cornerRadius = context.dp(3).toFloat()
    }

    fun close() {
        tab.source.removeObserver(observer)
        main.removeCallbacks(clearLater)
        page?.close()
    }

    // ------------------------------------------------------------------ what to show

    /** Shows [tab]'s place (after it changed, or for the first time). */
    fun load(force: Boolean = false) {
        val place = tab.place
        page?.close()
        page = when {
            tab.query != null -> null
            MixPlace.isHome(place) -> MixHome(screen, this)
            MixPlace.category(place) == MixCategory.APP -> MixApps(screen, this)
            else -> null
        }
        pageHolder.removeAllViews()
        page?.let { pageHolder.addView(it.view, FrameLayout.LayoutParams(MATCH, MATCH)) }
        pageHolder.visibility = if (page != null) View.VISIBLE else View.GONE
        refresh.visibility = if (page != null) View.GONE else View.VISIBLE
        if (page != null) {
            empty.visibility = View.GONE
            bar.visibility = View.GONE
            main.removeCallbacks(clearLater)
            loading = false
            error = null
            files = null
            screen.changed(this)
            return
        }
        restored = false
        look()
        tab.source.open(place, tab.query, force)
    }

    /** View mode, order and columns of this place. */
    fun look() {
        adapter.place = tab.place
        adapter.mode = MixStore.mode(tab.place)
        adapter.order = MixStore.order(tab.place)
        adapter.showsPlaces = tab.query != null || MixPlace.category(tab.place) != null
        adapter.cameFrom = tab.cameFrom
        spans()
    }

    /** After the view mode / order / an option was changed. */
    fun relook() {
        page?.let {
            it.relook()
            screen.changed(this)
            return
        }
        refresh.isEnabled = MixPrefs.pullRefresh || MixPrefs.pullHidden
        val first = firstVisible()
        look()
        adapter.rebuild()
        spans()
        first?.let { p -> adapter.position(p).takeIf { it >= 0 }?.let { layout.scrollToPositionWithOffset(it, 0) } }
        screen.changed(this)
    }

    private fun firstVisible(): Path? {
        var i = layout.findFirstVisibleItemPosition()
        if (i <= 0) return null
        while (i < adapter.itemCount) (adapter.at(i) as? FileItem)?.let { return it.path } ?: i++
        return null
    }

    fun reload() {
        page?.let {
            it.reload()
            return
        }
        MixFolder.forget()
        MixThumbs.retry()
        askAgain = true
        MixPlace.path(tab.place)?.let { p -> screen.refreshArchive(p) }
        bar.visibility = View.VISIBLE
        tab.source.reload()
    }

    private fun width(): Int {
        val w = view.width
        return if (w > 0) w else context.resources.displayMetrics.widthPixels
    }

    /** Modes with several files next to each other: two fingers change how many. */
    private val tiled get() = adapter.mode == MixMode.GRID || adapter.mode == MixMode.GALLERY || adapter.mode == MixMode.WRAPPED || adapter.mode == MixMode.MINIMAL

    private fun usual(): Int {
        val w = width() / context.resources.displayMetrics.density / (MixPrefs.rowScale / 100f)
        return when (adapter.mode) {
            MixMode.GRID -> (w / 98).toInt().coerceAtLeast(2)
            MixMode.GALLERY -> (w / 128).toInt().coerceAtLeast(2)
            MixMode.WRAPPED, MixMode.MINIMAL -> (w / 185).toInt().coerceAtLeast(1)
            else -> 1
        }
    }

    fun spans() {
        val n = if (tiled) (usual() + MixPrefs.moreColumns(adapter.mode)).coerceIn(1, 12) else 1
        val tile = width() / n
        adapter.px = if ((adapter.mode == MixMode.GRID || adapter.mode == MixMode.GALLERY) && tile > 420) 384 else MixPrefs.thumbQuality.coerceIn(96, 384)
        if (layout.spanCount != n) {
            layout.spanCount = n
            list.requestLayout()
        }
    }

    /** One step of two fingers sideways: +1 = everything bigger. */
    private fun bigger(step: Int): Boolean {
        if (tiled) {
            val before = layout.spanCount
            val n = (before - step).coerceIn(1, 12)
            if (n == before) return false
            MixPrefs.setMoreColumns(adapter.mode, n - usual())
            val first = firstVisible()
            spans()
            adapter.refreshAll()
            first?.let { p -> adapter.position(p).takeIf { it >= 0 }?.let { layout.scrollToPositionWithOffset(it, 0) } }
        } else {
            val n = (MixPrefs.iconScale + step * 12).coerceIn(64, 280)
            if (n == MixPrefs.iconScale) return false
            MixPrefs.iconScale = n
            adapter.refreshAll()
        }
        return true
    }

    /** One step of two fingers up / down: +1 = longer distance = bigger names. */
    private fun largerNames(step: Int): Boolean {
        val n = (MixPrefs.nameScale + step * 6).coerceIn(46, 256)
        if (n == MixPrefs.nameScale) return false
        MixPrefs.nameScale = n
        adapter.refreshAll()
        return true
    }

    /** Two fingers: sideways = size of the pictures (columns), up / down = size of the names. The first direction counts. */
    @Suppress("ClickableViewAccessibility")
    private fun pinch() {
        var pinching = false
        var axis = 0
        var refX = 0f
        var refY = 0f
        var changed = false
        fun track(e: MotionEvent) {
            if (e.pointerCount < 2) return
            val x = kotlin.math.abs(e.getX(0) - e.getX(1))
            val y = kotlin.math.abs(e.getY(0) - e.getY(1))
            when (e.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                    axis = 0
                    refX = x
                    refY = y
                }
                MotionEvent.ACTION_MOVE -> {
                    if (axis == 0) {
                        val dx = kotlin.math.abs(x - refX)
                        val dy = kotlin.math.abs(y - refY)
                        if (maxOf(dx, dy) < context.dp(18)) return
                        axis = if (dx >= dy) 1 else 2
                        refX = x
                        refY = y
                    }
                    if (axis == 1) {
                        val step = context.dp(if (tiled) 44 else 14)
                        while (kotlin.math.abs(x - refX) >= step) {
                            val up = x > refX
                            changed = bigger(if (up) 1 else -1) || changed
                            refX += if (up) step else -step
                        }
                    } else {
                        val step = context.dp(12)
                        while (kotlin.math.abs(y - refY) >= step) {
                            val up = y > refY
                            changed = largerNames(if (up) 1 else -1) || changed
                            refY += if (up) step else -step
                        }
                    }
                }
            }
        }
        list.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) pinching = false
                if (!MixPrefs.pinch) return false
                if (e.pointerCount > 1 && !pinching) {
                    pinching = true
                    changed = false
                    rv.parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (pinching) track(e)
                return pinching
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                track(e)
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    pinching = false
                    // the other tabs get the same sizes
                    if (changed) screen.sizesChanged(this@MixPane)
                    changed = false
                }
            }
        })
    }

    // ------------------------------------------------------------------ loading

    private fun onList(state: Stateful<List<FileItem>>) {
        if (page != null) return
        val place = tab.place + tab.query
        val got = state.value
        val searching = tab.query != null || MixPlace.category(tab.place) != null
        loading = state is Loading
        error = (state as? Failure)?.throwable?.let { readable(it) }
        if (got == null && state is Loading) {
            if (filesOf == place && files != null) {
                bar.visibility = View.VISIBLE
                screen.changed(this)
                return
            }
            // seen before: show that at once, the new list comes when it is ready
            val old = if (tab.query == null) MixLists.get(tab.place) else null
            if (old != null) {
                main.removeCallbacks(clearLater)
                files = old
                filesOf = place
                bar.visibility = View.VISIBLE
                empty.visibility = View.GONE
                apply(false)
                restore()
                return
            }
            // a fast folder should not flicker: keep the old rows for a moment
            files = null
            main.removeCallbacks(clearLater)
            main.postDelayed(clearLater, 140)
            empty.visibility = View.GONE
            screen.changed(this)
            return
        }
        main.removeCallbacks(clearLater)
        bar.visibility = if (state is Loading) View.VISIBLE else View.GONE
        val same = filesOf == place && files != null
        files = got.orEmpty()
        filesOf = place
        if (state is Success && tab.query == null) MixLists.put(tab.place, files!!)
        apply(same)
        if (state !is Loading && askAgain) {
            askAgain = false
            adapter.refreshVisible(layout.findFirstVisibleItemPosition().coerceAtLeast(0), layout.findLastVisibleItemPosition())
        }
        if (state !is Loading || (searching && adapter.itemCount > 0)) restore()
    }

    private fun readable(e: Throwable): String {
        val t = e.message ?: e.javaClass.simpleName
        return when {
            e is java8.nio.file.AccessDeniedException || t.contains("EACCES") || t.contains("Permission denied") -> "No access to this folder"
            e is java8.nio.file.NoSuchFileException || t.contains("ENOENT") -> "This folder doesn't exist"
            else -> t
        }
    }

    // ------------------------------------------------------------------ files dragged to an edge

    /** The list moves under the dragged files. */
    fun scrollBy(dy: Int): Boolean {
        if (page != null || !list.canScrollVertically(if (dy > 0) 1 else -1)) return false
        list.scrollBy(0, dy)
        return true
    }

    /** The folder row at this point of the screen, or null. */
    fun folderAt(rawX: Int, rawY: Int): View? {
        if (page != null) return null
        val p = IntArray(2)
        list.getLocationOnScreen(p)
        val v = list.findChildViewUnder((rawX - p[0]).toFloat(), (rawY - p[1]).toFloat()) ?: return null
        val f = (list.getChildViewHolder(v) as? MixAdapter.FileHolder)?.file ?: return null
        return v.takeIf { f.attributes.isDirectory && f.path !in tab.marks }
    }

    /** Hidden files, filter words, kinds: what is left goes to the list. */
    fun apply(same: Boolean = true) {
        val all = files ?: return
        val hidden = screen.showHidden
        val name = MixMatch.of(tab.filter, MixPrefs.filterMode)
        val kind = tab.kind
        val chip = tab.chip
        val out = if (hidden && tab.filter.isEmpty() && kind == null && chip.isEmpty()) all else all.filter { f ->
            (hidden || !f.isHidden) && (tab.filter.isEmpty() || name(f.name)) && (kind == null || ofKind(f, kind)) && (chip.isEmpty() || extension(f) == chip)
        }
        adapter.cameFrom = tab.cameFrom
        adapter.submit(out, same)
        // things that are gone can't stay marked
        if (tab.marks.isNotEmpty() && !loading) {
            val there = HashMap<Path, FileItem>().apply { all.forEach { put(it.path, it) } }
            tab.marks.keys.toList().forEach { p -> there[p]?.let { tab.marks[p] = it } ?: tab.marks.remove(p) }
        }
        adapter.setSelected(tab.marks.keys)
        val none = adapter.itemCount == 0 && !loading
        empty.visibility = if (none) View.VISIBLE else View.GONE
        if (none) emptyText.text = error ?: "No item"
        screen.changed(this)
    }

    private fun ofKind(f: FileItem, kind: String): Boolean = when (kind) {
        "folder" -> f.attributes.isDirectory
        else -> f.attributes.isDirectory && tab.query == null || f.name.substringAfterLast('.', "").lowercase() in MixCategory.extensions[kind].orEmpty()
    }

    private fun extension(f: FileItem) = f.name.substringAfterLast('.', "").uppercase()

    /** "ALL • JPG • PNG" for category pages, most used first */
    fun chips(): List<String> {
        val all = files ?: return emptyList()
        return all.filter { !it.attributes.isDirectory && it.name.drop(1).contains('.') }.groupingBy { extension(it) }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key }.take(24)
    }

    fun save() {
        if (page == null && restored) tab.scroll[tab.place + tab.query] = layout.onSaveInstanceState()
    }

    private fun restore() {
        if (restored) return
        restored = true
        val from = tab.cameFrom
        val state = tab.scroll[tab.place + tab.query]
        when {
            state != null -> layout.onRestoreInstanceState(state)
            from != null && adapter.position(from) >= 0 -> layout.scrollToPositionWithOffset(adapter.position(from), context.dp(150))
            else -> layout.scrollToPosition(0)
        }
        // coming back from a sub-folder: make sure its row is visible
        if (from != null && state != null) list.post {
            val i = adapter.position(from)
            if (i >= 0 && (i < layout.findFirstVisibleItemPosition() || i > layout.findLastVisibleItemPosition())) layout.scrollToPositionWithOffset(i, context.dp(150))
        }
    }

    /** Scrolls to a file that was just made / renamed, as soon as it is in the list. */
    fun reveal(path: Path, tries: Int = 14) {
        val i = adapter.position(path)
        if (i >= 0) {
            tab.cameFrom = path
            adapter.cameFrom = path
            adapter.notifyItemChanged(i)
            if (i < layout.findFirstCompletelyVisibleItemPosition() || i > layout.findLastCompletelyVisibleItemPosition()) layout.scrollToPositionWithOffset(i, context.dp(120))
        } else if (tries > 0) {
            main.postDelayed({ reveal(path, tries - 1) }, 250)
        }
    }

    // ------------------------------------------------------------------ marking

    override val selecting get() = tab.marks.isNotEmpty()

    override fun open(file: FileItem) = screen.open(file)

    override fun canSelect(file: FileItem): Boolean = screen.canMark(file)

    override fun toggle(file: FileItem) {
        if (tab.marks.remove(file.path) == null) {
            if (screen.singlePick) tab.marks.clear()
            tab.marks[file.path] = file
        }
        marked()
    }

    fun mark(items: Collection<FileItem>) {
        tab.marks.clear()
        items.forEach { tab.marks[it.path] = it }
        marked()
    }

    fun clearMarks() {
        if (tab.marks.isEmpty()) return
        tab.marks.clear()
        marked()
    }

    private fun marked() {
        adapter.setSelected(tab.marks.keys)
        page?.marked()
        screen.changed(this)
    }

    override fun dropOn(paths: List<Path>, folder: Path) = screen.dropped(this, paths, folder)

    val isWritable: Boolean get() = MixPlace.path(tab.place)?.let { !it.fileSystem.isReadOnly } ?: false
    val linuxDir: String? get() = MixPlace.path(tab.place)?.takeIf { it.isLinuxPath }?.toString()

    @Suppress("unused")
    private val hiddenSetting get() = Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat

    @Suppress("unused")
    private fun <T> Stateful<T>.isDone() = this is Success
}

/** Home and Apps: pages that are not a list of files. */
interface MixPage {
    val view: View

    /** what Select all / the counter work with */
    val files: List<FileItem> get() = emptyList()

    /** second line of the title */
    val summary: String
    fun relook()
    fun reload()
    fun marked() = Unit
    fun close() = Unit
}
