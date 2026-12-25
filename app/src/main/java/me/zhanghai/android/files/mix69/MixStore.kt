package me.zhanghai.android.files.mix69

import androidx.annotation.DrawableRes
import java8.nio.file.Path
import java8.nio.file.Paths
import java.io.File
import java.net.URI
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.extension
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.navigation.NavigationRootMapLiveData
import me.zhanghai.android.files.provider.archive.archiveFile
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.document.documentTreeUri
import me.zhanghai.android.files.provider.document.isDocumentPath
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.util.valueCompat
import org.json.JSONObject

/** The seven ways to show a list. */
enum class MixMode(val title: String, @DrawableRes val icon: Int) {
    COMPACT("Compact", R.drawable.mix_ic_format_list_bulleted),
    COLUMNED("Columned", R.drawable.mix_ic_toc),
    DETAILED("Detailed", R.drawable.mix_ic_view_list),
    WRAPPED("Wrapped", R.drawable.mix_ic_view_quilt),
    MINIMAL("Minimal", R.drawable.mix_ic_reorder),
    GRID("Grid", R.drawable.mix_ic_view_module),
    GALLERY("Gallery", R.drawable.mix_ic_grid_view),
}

enum class MixOrder(val title: String, @DrawableRes val icon: Int) {
    NAME_UP("Name (A - Z)", R.drawable.mix_ic_sort_by_alpha),
    NAME_DOWN("Name (Z - A)", R.drawable.mix_ic_sort_by_alpha_rev),
    SIZE_UP("Size (Smaller)", R.drawable.mix_ic_sort_up),
    SIZE_DOWN("Size (Larger)", R.drawable.mix_ic_sort),
    DATE_UP("Date (Older)", R.drawable.mix_ic_history),
    DATE_DOWN("Date (Newer)", R.drawable.mix_ic_update),
    TYPE_UP("Type (Ascending)", R.drawable.mix_ic_extension),
    TYPE_DOWN("Type (Descending)", R.drawable.mix_ic_extension),
    SHUFFLED("Shuffled", R.drawable.mix_ic_shuffle),
}

/** Where a tab can be: a folder, the Home page or a category. */
object MixPlace {
    const val HOME = "mix:home"
    private const val CAT = "mix:cat/"

    fun ofCategory(id: String) = CAT + id
    fun category(place: String): String? = if (place.startsWith(CAT)) place.removePrefix(CAT) else null
    fun isHome(place: String) = place == HOME
    fun isFolder(place: String) = !place.startsWith("mix:")

    fun of(path: Path): String = if (path.isLinuxPath) path.toString() else path.toUri().toString()

    fun path(place: String): Path? {
        if (!isFolder(place)) return null
        return runCatching { if (place.startsWith("/")) Paths.get(place) else Paths.get(URI.create(place)) }.getOrNull()
    }

    fun parent(place: String): String? = path(place)?.parent?.let { of(it) }

    /** "Internal storage/Android/media" */
    fun long(path: Path): String {
        if (path.isArchivePath) {
            val inside = path.toString().trim('/')
            return long(path.archiveFile) + if (inside.isEmpty()) "" else "/$inside"
        }
        if (path.isDocumentPath && MixStorage.rootOf(path) == null) {
            // a bookmark into a cloud that is not in the list of storages itself
            val rest = path.toString().trim('/')
            return MixNames.tree(path) + if (rest.isEmpty()) "" else "/$rest"
        }
        val root = MixStorage.rootOf(path) ?: return path.toUserFriendlyString()
        val rest = path.toString().removePrefix(root.first.toString()).trim('/')
        return if (rest.isEmpty()) root.second else root.second + "/" + rest
    }

    fun title(place: String): String {
        if (isHome(place)) return "Home"
        category(place)?.let { return MixCategory.title(it) }
        val path = path(place) ?: return place.substringAfterLast('/').ifEmpty { place }
        MixStorage.rootName(path)?.let { return it }
        return path.name
    }
}

/** Storages (internal, SD card, servers, picked folders) and how full they are. */
object MixStorage {
    private val inner: String by lazy { android.os.Environment.getExternalStorageDirectory().path }

    /** Android says "Internal shared storage"; short is nicer. Own names stay. */
    fun nameOf(name: String, path: String) = if (path == inner && name == "Internal shared storage") "Internal storage" else name

    /** The storage that holds [path]: its top folder and its name. */
    fun rootOf(path: Path): Pair<Path, String>? {
        val map = NavigationRootMapLiveData.valueCompat
        var p: Path? = path
        while (p != null) {
            map[p]?.let { return p!! to nameOf(it.getName(application), p) }
            p = p.parent ?: if (p.isArchivePath) p.archiveFile.parent else null
        }
        return null
    }

    /** Clouds often have no readable name of their own ("/", "acc=4;doc=…"): then a name is made from what they are. */
    fun nameOf(name: String, path: Path?): String =
        if (path != null && path.isDocumentPath) MixNames.better(name, path) else nameOf(name, path?.toString().orEmpty())

    fun rootName(path: Path): String? = NavigationRootMapLiveData.valueCompat[path]?.let { nameOf(it.getName(application), path) }

    class Space(val total: Long, val free: Long) {
        val used get() = total - free
        val percent get() = if (total > 0) (used * 100 / total).toInt() else 0
    }

    fun space(path: Path): Space? {
        if (!path.isLinuxPath) return null
        val f = File(path.toString())
        val t = f.totalSpace
        return if (t <= 0) null else Space(t, f.usableSpace)
    }

    /** Folders from the storage's top folder down to [path] (the top one first). */
    fun trail(path: Path): List<Path> {
        val root = rootOf(path)?.first
        val list = ArrayList<Path>()
        var p: Path? = path
        while (p != null) {
            // the top of an archive is the archive file itself
            list.add(0, p)
            if (p == root) break
            p = p.parent ?: if (p.isArchivePath) p.archiveFile.parent else null
        }
        return list
    }
}

/** Readable names for folders that come from other apps (Google Drive, RSAF / rclone, Termux ...). */
object MixNames {
    private val labels = HashMap<String, String>()

    /** Name of the app the files come from. */
    private fun app(authority: String): String = labels.getOrPut(authority) {
        runCatching {
            val pm = application.packageManager
            pm.resolveContentProvider(authority, 0)?.applicationInfo?.loadLabel(pm)?.toString()
        }.getOrNull()?.ifBlank { null } ?: authority.substringAfterLast("com.").substringBefore('.').ifEmpty { authority }
    }

    private fun words(t: String) = if (t.any { it.isUpperCase() }) t else t.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    private fun bad(name: String) = name.isBlank() || name.all { it == '/' } || name.contains("encoded=") || name.contains("acc=") || name.contains("%3A") || name.contains("%2F")

    fun better(name: String, path: Path): String = if (bad(name)) tree(path) else name.trimEnd('/').removeSuffix(":").ifEmpty { tree(path) }

    /** "Ggcr Com" for the rclone remote "ggcr com:", "Drive" for Google Drive. */
    fun tree(path: Path): String {
        val uri = runCatching { path.documentTreeUri }.getOrNull() ?: return path.toString()
        val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        val remote = id.substringBefore(':', "")
        val rest = id.substringAfter(':', "").trim('/')
        return when {
            remote.isNotBlank() && !bad(remote) && remote.length < 40 && uri.authority != "com.android.externalstorage.documents" ->
                words(remote) + if (rest.isEmpty()) "" else "/$rest"
            else -> app(uri.authority.orEmpty())
        }
    }
}

/** View mode and sorting, kept per folder (sub-folders follow) or for the whole app. */
object MixStore {
    private const val VIEWS = "views"
    private const val SORTS = "sorts"
    private const val GLOBAL = "*"

    private val cache = HashMap<String, JSONObject>()
    private fun map(name: String): JSONObject = cache.getOrPut(name) {
        runCatching { JSONObject(MixPrefs.str(name, "{}")) }.getOrElse { JSONObject() }
    }

    private fun save(name: String) = MixPrefs.putStr(name, map(name).toString())

    fun reload() = cache.clear()

    private fun find(name: String, place: String, global: Boolean, inherit: Boolean): String? {
        val m = map(name)
        if (global) return m.optString(GLOBAL).ifEmpty { null }
        m.optString(place).ifEmpty { null }?.let { return it }
        if (inherit && place.startsWith("/")) {
            var p = place.trimEnd('/').substringBeforeLast('/', "")
            while (p.isNotEmpty()) {
                m.optString(p).ifEmpty { null }?.let { return it }
                p = p.substringBeforeLast('/', "")
            }
        }
        return m.optString(GLOBAL).ifEmpty { null }
    }

    private fun put(name: String, place: String, value: String, global: Boolean) {
        val m = map(name)
        if (global) {
            // one mode everywhere: forget what single folders had
            m.keys().asSequence().toList().forEach { m.remove(it) }
            m.put(GLOBAL, value)
        } else {
            m.put(place, value)
        }
        // keep the list small
        if (m.length() > 400) m.keys().asSequence().toList().take(100).filter { it != GLOBAL }.forEach { m.remove(it) }
        save(name)
    }

    private fun defaultMode(place: String): MixMode = when (MixPlace.category(place)) {
        MixCategory.IMAGE -> MixMode.GALLERY
        MixCategory.VIDEO -> MixMode.GRID
        MixCategory.APP -> MixMode.GRID
        MixCategory.RECENT -> MixMode.COLUMNED
        null -> if (MixPlace.isHome(place)) MixMode.COMPACT else MixMode.DETAILED
        else -> MixMode.DETAILED
    }

    fun mode(place: String): MixMode {
        val global = MixPrefs.viewGlobal && MixPlace.isFolder(place)
        return find(VIEWS, place, global, MixPlace.isFolder(place))?.let { v -> MixMode.entries.find { it.name == v } }
            ?.takeIf { MixPlace.isFolder(place) || map(VIEWS).has(place) }
            ?: defaultMode(place)
    }

    fun setMode(place: String, mode: MixMode) = put(VIEWS, place, mode.name, MixPrefs.viewGlobal && MixPlace.isFolder(place))

    fun order(place: String): MixOrder {
        if (isPlain(place)) return MixOrder.NAME_UP
        val v = find(SORTS, place, false, MixPlace.isFolder(place) && MixPrefs.sortRecursive)
        val own = v?.let { s -> MixOrder.entries.find { it.name == s } }
        if (!MixPlace.isFolder(place)) return own?.takeIf { map(SORTS).has(place) } ?: MixOrder.DATE_DOWN
        return own ?: MixOrder.NAME_UP
    }

    private fun isPlain(place: String) = MixPlace.isHome(place)

    fun setOrder(place: String, order: MixOrder) = put(SORTS, place, order.name, false)

    private var seed = java.util.Random().nextInt()
    fun shuffle() {
        seed = java.util.Random().nextInt()
    }

    fun comparator(order: MixOrder): Comparator<FileItem> {
        val name: Comparator<FileItem> =
            if (MixPrefs.alphanumeric) compareBy<FileItem> { it.nameCollationKey } else compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        fun size(f: FileItem) = if (f.attributes.isDirectory) 0L else f.attributes.size()
        val main: Comparator<FileItem> = when (order) {
            MixOrder.NAME_UP -> name
            MixOrder.NAME_DOWN -> Comparator { a, b -> name.compare(b, a) }
            MixOrder.SIZE_UP -> compareBy<FileItem> { size(it) }.then(name)
            MixOrder.SIZE_DOWN -> compareByDescending<FileItem> { size(it) }.then(name)
            MixOrder.DATE_UP -> compareBy<FileItem> { it.attributes.lastModifiedTime().toMillis() }.then(name)
            MixOrder.DATE_DOWN -> compareByDescending<FileItem> { it.attributes.lastModifiedTime().toMillis() }.then(name)
            MixOrder.TYPE_UP -> compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.extension }.then(name)
            MixOrder.TYPE_DOWN -> compareByDescending<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.extension }.then(name)
            MixOrder.SHUFFLED -> {
                val s = seed
                compareBy { (it.name.hashCode() xor s) * -0x61c88647 }
            }
        }
        val folders = MixPrefs.foldersFirst
        val files = MixPrefs.filesFirst && !folders
        val dots = MixPrefs.dotFirst
        val pins = MixPins.all
        val group = Comparator<FileItem> { a, b ->
            var c = 0
            if (pins.isNotEmpty()) {
                val x = a.path.toString() in pins
                val y = b.path.toString() in pins
                if (x != y) c = if (x) -1 else 1
            }
            if (c == 0 && (folders || files)) {
                val x = a.attributes.isDirectory
                val y = b.attributes.isDirectory
                if (x != y) c = if (x == folders) -1 else 1
            }
            if (c == 0 && dots) {
                val x = a.name.startsWith(".")
                val y = b.name.startsWith(".")
                if (x != y) c = if (x) -1 else 1
            }
            c
        }
        return group.then(main)
    }

    /** Header above a file when "Sections" is on. */
    fun section(f: FileItem, order: MixOrder, now: Long): String = when (order) {
        MixOrder.NAME_UP, MixOrder.NAME_DOWN, MixOrder.SHUFFLED ->
            if (f.attributes.isDirectory && MixPrefs.foldersFirst) "Folders"
            else f.name.trimStart('.').take(1).uppercase().let { if (it.isEmpty() || !it[0].isLetter()) "#" else it }
        MixOrder.SIZE_UP, MixOrder.SIZE_DOWN -> {
            val s = f.attributes.size()
            when {
                f.attributes.isDirectory -> "Folders"
                s == 0L -> "Empty"
                s < 1L shl 20 -> "Smaller than 1 MiB"
                s < 10L shl 20 -> "1 - 10 MiB"
                s < 100L shl 20 -> "10 - 100 MiB"
                s < 1L shl 30 -> "100 MiB - 1 GiB"
                else -> "Larger than 1 GiB"
            }
        }
        MixOrder.DATE_UP, MixOrder.DATE_DOWN -> dateSection(f.attributes.lastModifiedTime().toMillis(), now)
        MixOrder.TYPE_UP, MixOrder.TYPE_DOWN ->
            if (f.attributes.isDirectory) "Folders" else f.extension.substringAfterLast('.').uppercase().ifEmpty { "No extension" }
    }

    fun dateSection(ms: Long, now: Long): String {
        val day = 86_400_000L
        val today = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
        val n = java.util.Calendar.getInstance().apply { timeInMillis = now }
        return when {
            now - ms in 0 until 60_000L -> "Just now"
            ms >= today -> "Today"
            ms >= today - day -> "Yesterday"
            ms >= today - 6 * day -> "This week"
            c.get(java.util.Calendar.YEAR) == n.get(java.util.Calendar.YEAR) ->
                java.text.SimpleDateFormat("MMMM", java.util.Locale.getDefault()).format(java.util.Date(ms))
            else -> c.get(java.util.Calendar.YEAR).toString()
        }
    }
}
