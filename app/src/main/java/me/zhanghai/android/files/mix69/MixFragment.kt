package me.zhanghai.android.files.mix69

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import java8.nio.file.Path
import java8.nio.file.Paths
import kotlin.math.abs
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.asMimeTypeOrNull
import me.zhanghai.android.files.file.extension
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.filelist.PickOptions
import me.zhanghai.android.files.mod69.Mod69DocumentsProvider
import me.zhanghai.android.files.mod69.Mod69Edge
import me.zhanghai.android.files.mod69.Mod69LastPick
import me.zhanghai.android.files.mod69.Mod69Recent
import me.zhanghai.android.files.provider.archive.archiveFile
import me.zhanghai.android.files.provider.archive.archiveRefresh
import me.zhanghai.android.files.provider.archive.createArchiveRootPath
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.asFileNameOrNull
import me.zhanghai.android.files.util.createManageAppAllFilesAccessPermissionIntent
import me.zhanghai.android.files.util.extraPath
import me.zhanghai.android.files.util.extraPathList
import me.zhanghai.android.files.util.supportsExternalStorageManager
import me.zhanghai.android.files.util.takeIfNotEmpty
import me.zhanghai.android.files.util.valueCompat

/**
 * 69 mod: the MiXplorer-style file screen. It only uses the engine of Material Files (reading folders, copying, servers, thumbnails);
 * everything on screen is its own. [MixPrefs.on] switches between this and the normal look.
 */
class MixFragment : Fragment() {
    /** Survives turning the phone. */
    class State : ViewModel() {
        val tabs = MixTabList()
        var ready = false
        var pick: PickOptions? = null
        var pickName: String? = null
        var askedStorage = false
        var askedNotifications = false

        override fun onCleared() = tabs.list.forEach { it.close() }
    }

    lateinit var state: State
        private set
    val tabs: MixTabList get() = state.tabs
    val tab: MixTab get() = tabs.current
    val pick: PickOptions? get() = state.pick
    val singlePick: Boolean get() = pick?.let { !it.allowMultiple } ?: false

    private val panes = HashMap<MixTab, MixPane>()
    val pane: MixPane? get() = panes[tabs.current]

    lateinit var drawer: DrawerLayout
        private set
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var pager: Pager
    private lateinit var bottomBox: LinearLayout
    lateinit var bars: MixBars
        private set
    lateinit var side: MixSide
        private set
    private var tabBar: MixTabBar? = null
    private var pathBar: MixPathBar? = null
    private lateinit var statusSpace: View
    private lateinit var navSpace: View
    private val pages = Pages()
    private var edge: MixDrag.Edge? = null
    private val main = Handler(Looper.getMainLooper())
    val ctx: Context get() = requireContext()

    /** 0 = the only panel, 1 / 2 = one of two panels */
    private val panel: Int get() = arguments?.getInt(ARG_PANEL) ?: 0
    private val startIntent: Intent
        get() = @Suppress("DEPRECATION") (arguments?.getParcelable(ARG_INTENT) ?: Intent())

    val showHidden: Boolean get() = Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat

    private val askStorage = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { reloadAll() }
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val askAllFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { reloadAll() }

    // ------------------------------------------------------------------ start

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = ViewModelProvider(this)[State::class.java]
        if (!state.ready) {
            state.ready = true
            start(startIntent)
        }
        requireActivity().onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
    }

    private fun start(intent: Intent) {
        val options = pickOptions(intent)
        var path = intent.extraPath
        if (intent.action == "me.zhanghai.android.files.intent.action.VIEW_DOWNLOADS") {
            path = Paths.get(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).path)
        } else if (path != null && options == null) {
            val mime = intent.type?.asMimeTypeOrNull()
            if (mime != null && path.isArchiveLike(mime)) path = path.createArchiveRootPath()
        }
        if (options != null) {
            // another app wants a file / folder: one tab at the last place, the saved tabs stay as they are
            state.pick = options
            state.pickName = options.fileName
            tabs.remember = false
            val at = path ?: Mod69LastPick.initialPath(ctx, intent) ?: Settings.FILE_LIST_DEFAULT_DIRECTORY.valueCompat
            tabs.only(MixPlace.of(at))
            return
        }
        if (panel != 0) {
            tabs.remember = false
            tabs.only(path?.let { MixPlace.of(it) } ?: MixPlace.HOME)
            return
        }
        tabs.load()
        if (path != null) {
            val place = MixPlace.of(path)
            val there = tabs.list.indexOfFirst { it.place == place }
            tabs.active = if (there >= 0) there else tabs.add(place)
        }
    }

    private fun Path.isArchiveLike(mime: MimeType) = !isArchivePath && runCatching { FileKinds.isArchive(mime) }.getOrDefault(false)

    private fun pickOptions(intent: Intent): PickOptions? = when (val action = intent.action) {
        Intent.ACTION_GET_CONTENT, Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_CREATE_DOCUMENT -> {
            val create = action == Intent.ACTION_CREATE_DOCUMENT
            val mime = intent.type?.asMimeTypeOrNull() ?: MimeType.ANY
            val name = if (!create) null else intent.getStringExtra(Intent.EXTRA_TITLE)?.asFileNameOrNull()?.value ?: mime.extension?.let { "file.$it" } ?: "file"
            val more = if (create) null else intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.mapNotNull { it.asMimeTypeOrNull() }?.takeIfNotEmpty()
            PickOptions(
                if (create) PickOptions.Mode.CREATE_FILE else PickOptions.Mode.OPEN_FILE, name, action == Intent.ACTION_GET_CONTENT, more ?: listOf(mime),
                intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false), !create && intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false),
            )
        }
        Intent.ACTION_OPEN_DOCUMENT_TREE ->
            PickOptions(PickOptions.Mode.OPEN_DIRECTORY, null, false, emptyList(), intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false), false)
        else -> null
    }

    // ------------------------------------------------------------------ building the screen

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        drawer = DrawerLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(MATCH, MATCH)
            setBackgroundColor(mc(C.BG))
            setScrimColor(0xAA000000.toInt())
            drawerElevation = dp(if (MixSkin.current.isLight) 8 else 0).toFloat()
        }
        root = object : LinearLayout(ctx) {
            override fun dispatchDragEvent(e: android.view.DragEvent): Boolean {
                val p = IntArray(2)
                getLocationOnScreen(p)
                edge?.event(e, p[0], p[1])
                return super.dispatchDragEvent(e)
            }
        }.apply { orientation = LinearLayout.VERTICAL }
        drawer.addView(root, DrawerLayout.LayoutParams(MATCH, MATCH))
        side = MixSide(this)
        val screenW = resources.displayMetrics.widthPixels
        drawer.addView(side, DrawerLayout.LayoutParams((screenW * .62f).toInt().coerceIn(ctx.dp(220), ctx.dp(330)), MATCH, Gravity.START))
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                if (slideOffset > 0f) side.opened()
            }

            override fun onDrawerClosed(drawerView: View) = side.closed()
        })
        Mod69Edge.widen(drawer)
        build()
        return drawer
    }

    /** Puts tabs, path, list and bars together the way the settings say. Also used after a skin change. */
    private fun build() {
        if (MixPrefs.dualFull && panel == 0 && pick == null && tabs.list.size < 2) {
            // two panels need two tabs
            tabs.add(Environment.getExternalStorageDirectory().path, tabs.list.size)
            tabs.save()
        }
        wasDual = dual
        root.removeAllViews()
        root.setBackgroundColor(mc(C.BG))
        statusSpace = View(ctx).apply { setBackgroundColor(mc(if (MixPrefs.bottomBar) C.TAB_BAR else C.TITLE_BAR)) }
        navSpace = View(ctx).apply { setBackgroundColor(mc(if (MixPrefs.bottomBar) C.TITLE_BAR else C.TOOL_BAR)) }
        top = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        bottomBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tabBar = if (!MixPrefs.tabBar) null else MixTabBar(
            ctx, { MixMenus.tabs(this, it) }, { switchTo(it) }, { v, i -> MixMenus.tab(this, v, i) }, { closeTab(it) },
        )
        pathBar = if (!MixPrefs.breadcrumb) null else MixPathBar(
            ctx, { goBack() }, { home() }, { go(it) }, { v, p -> MixMenus.crumb(this, v, p) }, { MixMenus.path(this, it) },
        )
        bars = MixBars(this)
        root.addView(statusSpace, lp(MATCH, 0))
        root.addView(top, lp(MATCH, WRAP))
        if (!MixPrefs.bottomBar) top.addView(bars.titleRow, lp(MATCH, ctx.dp(48)))
        tabBar?.let { top.addView(it, lp(MATCH, ctx.dp(35))) }
        pathBar?.let { top.addView(it, lp(MATCH, ctx.dp(32))) }
        // the pages
        panes.values.forEach { it.save(); it.close() }
        panes.clear()
        pager = Pager(ctx)
        pager.adapter = pages
        pager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                if (dual) {
                    // the active tab is always one of the two on screen
                    if (tabs.active !in leftTab..leftTab + 1) focusTab(tabs.active.coerceIn(leftTab, leftTab + 1)) else dividers()
                    return
                }
                if (position !in tabs.list.indices || position == tabs.active) return
                tabs.active = position
                tabs.save()
                bars.closeSearch()
                render()
            }
        })
        root.addView(pager, lp(MATCH, 0, 1f))
        edge?.stop()
        edge = MixDrag.Edge(pager, { x, _ -> paneAt(x) }) { dir ->
            if (!dual && tabs.active + dir in tabs.list.indices) switchTo(tabs.active + dir)
        }
        root.addView(bottomBox, lp(MATCH, WRAP))
        bottomBox.addView(bars.toolRow, lp(MATCH, WRAP))
        if (MixPrefs.bottomBar) bottomBox.addView(bars.titleRow, lp(MATCH, ctx.dp(49)))
        root.addView(navSpace, lp(MATCH, 0))
        pager.setCurrentItem(if (dual) tabs.active.coerceAtMost(tabs.list.size - 2) else tabs.active, false)
        side.build()
        insets()
        render()
    }

    private fun insets() {
        val window = requireActivity().window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT < 35) @Suppress("DEPRECATION") {
            window.statusBarColor = 0
            window.navigationBarColor = 0
        }
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, drawer).apply {
            isAppearanceLightStatusBars = if (MixPrefs.bottomBar) MixSkin.current.tabIsLight else MixSkin.current.titleIsLight
            isAppearanceLightNavigationBars = if (MixPrefs.bottomBar) MixSkin.current.titleIsLight else MixSkin.current.isLight
        }
        ViewCompat.setOnApplyWindowInsetsListener(drawer) { _, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = i.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            // two panels: each one only keeps clear of the edges it touches
            val t = if (panel == 2 && !wide) 0 else b.top
            val bo = if (panel == 1 && !wide) 0 else maxOf(b.bottom, ime)
            height(statusSpace, t)
            height(navSpace, bo)
            root.setPadding(if (panel == 2 && wide) 0 else b.left, 0, if (panel == 1 && wide) 0 else b.right, 0)
            side.pad(t, bo, b.left)
            i
        }
        ViewCompat.requestApplyInsets(drawer)
    }

    private fun height(v: View, h: Int) {
        val p = v.layoutParams ?: return
        if (p.height != h) {
            p.height = h
            v.layoutParams = p
        }
    }

    override fun onDestroyView() {
        panes.values.forEach { it.save(); it.close() }
        panes.clear()
        MixPopup.close()
        super.onDestroyView()
    }

    private val jobs = MixJobs.Listener { started, ended ->
        if (view == null) return@Listener
        bars.render()
        if (started != null) main.postDelayed({
            if (view != null && isResumed && MixJobs.running.any { it.id == started.id } && started.id !in MixJobs.background) showJobs()
        }, 650)
        if (ended != null) pane?.let { p -> if (p.linuxDir == null && MixPlace.isFolder(p.tab.place)) main.postDelayed({ if (view != null) p.reload() }, 400) }
    }
    private val tasksChanged: () -> Unit = { if (view != null) bars.render() }
    private var jobWindow: MixJobWindow? = null

    fun showJobs() {
        if (MixJobs.running.isEmpty()) {
            say("Nothing is running")
            return
        }
        if (jobWindow?.isShowing == true) return
        jobWindow = MixJobWindow(ctx).also { it.show() }
    }

    override fun onStart() {
        super.onStart()
        MixJobs.listeners.add(jobs)
        MixTasks.listeners.add(tasksChanged)
        MixToast.attach(requireActivity())
        bars.render()
    }

    override fun onStop() {
        MixJobs.listeners.remove(jobs)
        MixTasks.listeners.remove(tasksChanged)
        super.onStop()
    }

    private var skinOf: String? = null
    private var layoutOf = ""
    private fun layoutKey() = MixPrefs.run { "$bottomBar$tabBar$toolBar$breadcrumb$splitBar$tabClose$rowScale$textScale$dualLandscape$dualFull" + str("buttons") }
    private var rowsOf = ""

    override fun onResume() {
        super.onResume()
        val skin = MixPrefs.skinJson
        val l = layoutKey()
        val k = MixPrefs.rowKey()
        // coming back from another app or a window: nothing is drawn again unless a setting was changed
        if (skinOf != null && (skinOf != skin || layoutOf != l)) build() else if (rowsOf.isNotEmpty() && rowsOf != k) relookAll()
        skinOf = skin
        layoutOf = l
        rowsOf = k
        access()
    }

    fun rebuild() {
        skinOf = MixPrefs.skinJson
        layoutOf = layoutKey()
        rowsOf = MixPrefs.rowKey()
        build()
    }

    /** After an options window: only what was really changed is drawn again. */
    fun optionsChanged() {
        if (layoutOf != layoutKey()) rebuild() else if (rowsOf != MixPrefs.rowKey()) {
            rowsOf = MixPrefs.rowKey()
            relookAll()
        }
    }

    /** Two fingers changed the sizes in one tab: the others follow. */
    fun sizesChanged(from: MixPane) {
        rowsOf = MixPrefs.rowKey()
        panes.values.forEach { p ->
            if (p !== from) {
                p.spans()
                p.adapter.refreshAll()
            }
        }
    }

    private fun access() {
        if (Environment::class.supportsExternalStorageManager()) {
            if (!Environment.isExternalStorageManager()) {
                if (state.askedStorage) return
                state.askedStorage = true
                MixDialog(ctx, "Access to your files", cross = false).apply {
                    text("The app needs \"All files access\" to show and move your files. The next page has one switch for it.")
                    button("Later")
                    button("Open") {
                        runCatching { askAllFiles.launch(Environment::class.createManageAppAllFilesAccessPermissionIntent(ctx.packageName)) }
                    }
                    show()
                }
                return
            }
        } else if (ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            if (state.askedStorage) return
            state.askedStorage = true
            askStorage.launch(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !state.askedNotifications &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            state.askedNotifications = true
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ------------------------------------------------------------------ tabs as pages

    /** two tabs next to each other: always ("Full dual panel"), or while the phone lies on its side */
    private val dual: Boolean
        get() = panel == 0 && tabs.list.size > 1 && pick == null &&
            (MixPrefs.dualFull || (MixPrefs.dualLandscape && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE))
    private var wasDual = false

    /** with two panels: the tab in the left one */
    private val leftTab: Int get() = pager.currentItem.coerceIn(0, (tabs.list.size - 2).coerceAtLeast(0))

    private fun paneAt(rawX: Int): MixPane? {
        if (!dual) return pane
        val p = IntArray(2)
        pager.getLocationOnScreen(p)
        return tabs.list.getOrNull(leftTab + if (rawX - p[0] > pager.width / 2) 1 else 0)?.let { panes[it] }
    }

    private fun dividers() {
        val right = if (dual) tabs.list.getOrNull(leftTab + 1) else null
        for ((t, p) in panes) p.divider = t === right
    }

    private inner class Pages : PagerAdapter() {
        override fun getCount() = tabs.list.size
        override fun isViewFromObject(view: View, o: Any) = (o as MixPane).view === view
        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            val t = tabs.list[position]
            val p = panes.getOrPut(t) { MixPane(this@MixFragment, t) }
            (p.view.parent as? ViewGroup)?.removeView(p.view)
            container.addView(p.view)
            main.post { if (view != null) dividers() }
            return p
        }

        override fun destroyItem(container: ViewGroup, position: Int, o: Any) {
            o as MixPane
            o.save()
            container.removeView(o.view)
            // far away tabs are closed on screen; they come back where they were
            o.close()
            if (panes[o.tab] === o) panes.remove(o.tab)
        }

        override fun getItemPosition(o: Any): Int {
            o as MixPane
            val i = tabs.list.indexOf(o.tab)
            return if (i < 0 || panes[o.tab] !== o) POSITION_NONE else i
        }

        override fun getPageWidth(position: Int) = if (dual) .5f else 1f
    }

    /** Swipe between tabs; at the ends it can go round or open the side panel. */
    @Suppress("ClickableViewAccessibility")
    private inner class Pager(context: Context) : ViewPager(context) {
        private var x0 = 0f
        private var y0 = 0f
        private var atEnd = 0
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        init {
            id = View.generateViewId()
            offscreenPageLimit = 1
            overScrollMode = View.OVER_SCROLL_NEVER
            isSaveEnabled = false
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                x0 = e.x
                y0 = e.y
                atEnd = 0
                if (dual) {
                    val i = leftTab + if (e.x > width / 2f) 1 else 0
                    if (i in tabs.list.indices && i != tabs.active) post { focusTab(i) }
                }
            }
            if (!MixPrefs.swipeTabs) return false
            if (e.actionMasked == MotionEvent.ACTION_MOVE && e.pointerCount == 1) {
                val dx = e.x - x0
                // the pager itself does nothing at the first / last tab
                if (abs(dx) > slop * 3 && abs(dx) > abs(e.y - y0) * 2) {
                    val last = tabs.list.size - if (dual) 2 else 1
                    if ((dx > 0 && currentItem == 0) || (dx < 0 && currentItem >= last)) {
                        atEnd = if (dx > 0) -1 else 1
                        return true
                    }
                }
            }
            return runCatching { super.onInterceptTouchEvent(e) }.getOrDefault(false)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (atEnd != 0) {
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    val dx = e.x - x0
                    if (abs(dx) > width / 5) end(if (dx > 0) -1 else 1)
                }
                return true
            }
            if (!MixPrefs.swipeTabs) return false
            return runCatching { super.onTouchEvent(e) }.getOrDefault(false)
        }

        private fun end(dir: Int) {
            val n = tabs.list.size
            when {
                MixPrefs.swipeEnds -> if (dir < 0) openSide() else addTab()
                n > 1 && MixPrefs.tabLoop -> switchTo(if (dir < 0) n - 1 else 0)
            }
        }
    }

    private fun focusTab(i: Int) {
        tabs.active = i
        tabs.save()
        render()
    }

    fun switchTo(i: Int) {
        if (i !in tabs.list.indices) return
        bars.closeSearch()
        tabs.active = i
        tabs.save()
        if (dual) {
            if (i !in leftTab..leftTab + 1) pager.setCurrentItem(if (i < leftTab) i else i - 1, MixPrefs.animations)
        } else {
            pager.setCurrentItem(i, MixPrefs.animations && abs(pager.currentItem - i) == 1)
        }
        render()
    }

    /** After tabs were added, closed or moved. */
    fun tabsChanged() {
        tabs.save()
        if (dual != wasDual) {
            // one or two lists on screen: every page gets another width
            wasDual = dual
            pager.adapter = null
            pager.adapter = pages
        }
        pages.notifyDataSetChanged()
        pager.setCurrentItem(if (dual) tabs.active.coerceAtMost(tabs.list.size - 2) else tabs.active, false)
        render()
    }

    fun addTab(place: String = MixPlace.HOME, open: Boolean = true) {
        val i = tabs.add(place)
        if (open) tabs.active = i
        tabsChanged()
        if (!open) say("Opened in a new tab")
    }

    fun closeTab(i: Int) {
        if (tabs.list.size < 2) return
        tabs.remove(i)
        tabsChanged()
    }

    // ------------------------------------------------------------------ going places

    /** Opens a place in the current tab. */
    fun go(place: String, remember: Boolean = true) {
        closeSide()
        bars.closeSearch()
        val t = tab
        if (place == t.place && t.query == null) {
            pane?.reload()
            return
        }
        pane?.save()
        t.move(place, remember)
        arrive()
    }

    private fun arrive() {
        val place = tab.place
        MixPlace.path(place)?.let { p ->
            if (pick == null) {
                MixHistory.add(p.toString())
                if (p.isLinuxPath) Mod69Recent.add(p.toString())
            }
        }
        tabs.save()
        pane?.load()
        render()
    }

    fun go(path: Path) = go(MixPlace.of(path))

    /** The triangle and the Back key: where this tab was before. */
    fun goBack() {
        val t = tab
        if (t.query != null) {
            endSearch()
            return
        }
        if (t.history.isEmpty()) {
            up()
            return
        }
        pane?.save()
        val to = t.history.removeAt(t.history.size - 1)
        t.move(to, false)
        arrive()
    }

    val canGoBack: Boolean get() = tab.history.isNotEmpty() || tab.query != null

    /** One folder up; from the top of a storage to Home. */
    fun up(): Boolean {
        val place = tab.place
        if (MixPlace.isHome(place)) return false
        val path = MixPlace.path(place)
        val to = when {
            path == null -> MixPlace.HOME
            MixStorage.rootName(path) != null -> MixPlace.HOME
            path.isArchivePath && path.parent == null -> path.archiveFile.parent?.let { MixPlace.of(it) } ?: MixPlace.HOME
            else -> path.parent?.let { MixPlace.of(it) } ?: MixPlace.HOME
        }
        pane?.save()
        tab.move(to, true)
        arrive()
        return true
    }

    /** The house: top of this storage, then Home. */
    fun home() {
        val path = MixPlace.path(tab.place)
        val top = path?.let { MixStorage.rootOf(it)?.first }
        if (path != null && top != null && path != top) go(MixPlace.of(top)) else go(MixTabList.home)
    }

    private var exitAsked = 0L
    private fun back() {
        val t = tab
        when {
            drawer.isDrawerOpen(GravityCompat.START) -> closeSide()
            bars.searchOpen -> bars.closeSearch()
            t.marks.isNotEmpty() -> pane?.clearMarks()
            t.query != null -> endSearch()
            t.isFiltered -> {
                t.clearFilters()
                pane?.apply()
                render()
            }
            pick != null -> if (MixPlace.isHome(t.place) || !up()) requireActivity().finish()
            MixPrefs.backHistory && t.history.isNotEmpty() -> goBack()
            !MixPrefs.backHistory && up() -> {}
            System.currentTimeMillis() - exitAsked < 2200 -> requireActivity().finish()
            else -> {
                exitAsked = System.currentTimeMillis()
                say("Press again to exit")
            }
        }
    }

    fun openSide() = drawer.openDrawer(GravityCompat.START)
    fun closeSide() = drawer.closeDrawer(GravityCompat.START, MixPrefs.animations)

    fun search(q: MixQuery) {
        // searches need a real folder to start from
        val base = MixPlace.path(tab.place) ?: Paths.get(Environment.getExternalStorageDirectory().path)
        pane?.save()
        val t = tab
        if (!MixPlace.isFolder(t.place)) t.move(MixPlace.of(base))
        t.marks.clear()
        t.clearFilters()
        t.query = q.toString()
        pane?.load(true)
        render()
    }

    fun endSearch() {
        tab.query = null
        tab.marks.clear()
        pane?.load()
        render()
    }

    fun toggleHidden() {
        Settings.FILE_LIST_SHOW_HIDDEN_FILES.putValue(!showHidden)
        panes.values.forEach { it.apply() }
        say(if (showHidden) "Hidden files are shown" else "Hidden files are not shown")
        render()
    }

    fun reloadAll() = panes.values.forEach { it.reload() }
    fun relookAll() = panes.values.forEach { it.relook() }

    fun refreshArchive(path: Path) {
        if (path.isArchivePath) runCatching { path.archiveRefresh() }
    }

    // ------------------------------------------------------------------ drawing the bars

    fun changed(p: MixPane) {
        if (view != null && p.tab === tabs.current) render(false)
    }

    private var tabKey = ""
    fun render(all: Boolean = true) {
        val key = tabs.list.joinToString("|") { MixPlace.title(it.place) } + tabs.active
        if (all || key != tabKey) {
            tabKey = key
            tabBar?.render(tabs)
        }
        val t = tab
        val cat = MixPlace.category(t.place)
        val path = MixPlace.path(t.place)
        pathBar?.apply {
            when {
                cat != null && cat != MixCategory.APP && t.query == null -> {
                    val chips = listOf(ALL) + (pane?.chips() ?: emptyList())
                    renderChips(chips, t.chip.ifEmpty { ALL }, canGoBack) { c ->
                        t.chip = if (c == ALL) "" else c
                        pane?.apply(false)
                        render(false)
                    }
                }
                cat == MixCategory.APP -> renderChips(MixApps.kinds, MixApps.kind, canGoBack) { MixApps.kind = it; pane?.relook(); render(false) }
                path == null -> render(true, emptyList(), null, canGoBack)
                else -> {
                    val trail = MixStorage.trail(path)
                    val atTop = trail.size <= 1
                    val space = if (atTop) MixStorage.space(path) else null
                    val crumbs = (if (atTop && space != null) emptyList() else if (MixStorage.rootOf(path) != null) trail.drop(1) else trail)
                        .map { MixPlace.of(it) to MixPlace.title(MixPlace.of(it)) }
                    val usage = space?.let { "${MixFormat.size(it.used)} / ${MixFormat.size(it.total)}  ${it.percent}%" }
                    render(crumbs.isEmpty(), crumbs, usage, canGoBack)
                }
            }
        }
        bars.render()
        dividers()
    }

    fun onScrolled(dy: Int) {
        // "Show-hide bars by scrolling"
        if (abs(dy) < 6 || bars.searchOpen || tab.marks.isNotEmpty()) return
        val show = dy < 0
        if ((bars.toolRow.visibility == View.VISIBLE) != show && MixPrefs.toolBar) bars.toolRow.visibility = if (show) View.VISIBLE else View.GONE
        pathBar?.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun say(text: CharSequence) = MixToast.show(ctx, text)

    // ------------------------------------------------------------------ files

    fun canMark(file: FileItem): Boolean {
        val p = pick ?: return true
        return when (p.mode) {
            PickOptions.Mode.OPEN_FILE -> !file.attributes.isDirectory && FileKinds.matches(p.mimeTypes, file)
            PickOptions.Mode.CREATE_FILE -> false
            PickOptions.Mode.OPEN_DIRECTORY -> false
        }
    }

    fun open(file: FileItem) {
        val p = pick
        if (p != null) {
            when {
                file.attributes.isDirectory -> go(file.path)
                p.mode == PickOptions.Mode.OPEN_FILE -> if (FileKinds.matches(p.mimeTypes, file)) deliver(listOf(file.path)) else say("The other app can't use this file")
                p.mode == PickOptions.Mode.CREATE_FILE -> {
                    state.pickName = file.path.fileName.toString()
                    bars.render()
                }
                else -> {}
            }
            return
        }
        MixOps.open(this, file)
    }

    /** Gives the chosen files / folder to the app that asked. */
    fun deliver(paths: List<Path>) {
        val p = pick ?: return
        val dir = p.mode == PickOptions.Mode.OPEN_DIRECTORY
        val intent = Intent().apply {
            if (paths.size == 1) {
                val path = paths.single()
                data = if (dir && path.isLinuxPath) {
                    android.provider.DocumentsContract.buildTreeDocumentUri(Mod69DocumentsProvider.authority(ctx.packageName), path.toString())
                } else {
                    path.fileProviderUri
                }
                extraPath = path
            } else {
                clipData = ClipData(null, p.mimeTypes.map { it.value }.toTypedArray(), ClipData.Item(paths[0].fileProviderUri)).apply {
                    paths.drop(1).forEach { addItem(ClipData.Item(it.fileProviderUri)) }
                }
                extraPathList = paths
            }
            var f = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            if (!p.readOnly) f = f or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if (dir) f = f or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            addFlags(f)
        }
        paths.firstOrNull()?.let { first ->
            val d = if (dir) first else first.parent
            if (d != null && d.isLinuxPath) Mod69LastPick.save(ctx, d.toString())
        }
        requireActivity().setResult(Activity.RESULT_OK, intent)
        requireActivity().finish()
    }

    fun dropped(pane: MixPane, paths: List<Path>, folder: Path) {
        MixDrag.ask(ctx, paths, folder, MixPlace.path(pane.tab.place), { cb -> MixPicker.show(ctx, "Choose a folder", folder) { cb(it) } }) { what, target, onlyFiles ->
            MixOps.drop(this, paths, what, target, onlyFiles)
            panes.values.forEach { it.clearMarks() }
        }
    }

    /** is there something with this name in the open folder? */
    fun taken(name: String): Boolean = pane?.files?.any { it.path.fileName?.toString().equals(name, true) } ?: false

    fun onKey(code: Int, e: KeyEvent): Boolean {
        val p = pane ?: return false
        if (e.isCtrlPressed) {
            when (code) {
                KeyEvent.KEYCODE_A -> p.mark(p.shown)
                KeyEvent.KEYCODE_C -> MixOps.copy(this, false)
                KeyEvent.KEYCODE_X -> MixOps.copy(this, true)
                KeyEvent.KEYCODE_V -> MixTasks.list.lastOrNull()?.let { t -> MixPlace.path(tab.place)?.let { MixTasks.run(t, it, ctx) } }
                KeyEvent.KEYCODE_F -> bars.openSearch()
                KeyEvent.KEYCODE_T -> addTab()
                KeyEvent.KEYCODE_W -> closeTab(tabs.active)
                else -> return false
            }
            return true
        }
        if (code == KeyEvent.KEYCODE_FORWARD_DEL && p.selecting) {
            MixOps.delete(this)
            return true
        }
        return false
    }

    fun handle(intent: Intent) {
        if (intent.getBooleanExtra(MixJobs.EXTRA_SHOW, false)) main.postDelayed({ if (view != null) showJobs() }, 250)
        else intent.extraPath?.let { addTab(MixPlace.of(it)) }
    }

    companion object {
        private const val ARG_INTENT = "intent"
        private const val ARG_PANEL = "panel"
        const val ALL = "ALL"

        fun create(intent: Intent, panel: Int = 0) = MixFragment().apply {
            arguments = Bundle().apply {
                putParcelable(ARG_INTENT, intent)
                putInt(ARG_PANEL, panel)
            }
        }
    }

    @Suppress("unused")
    private val keep = FrameLayout::class
}
