package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.annotation.DrawableRes
import java8.nio.file.Paths
import java.io.File
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.getDescriptionCompat
import me.zhanghai.android.files.compat.isPrimaryCompat
import me.zhanghai.android.files.compat.pathCompat
import me.zhanghai.android.files.file.asExternalStorageUri
import me.zhanghai.android.files.provider.document.resolver.ExternalStorageProviderHacks
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.AddDocumentTreeActivity
import me.zhanghai.android.files.storage.AddExternalStorageShortcutActivity
import me.zhanghai.android.files.storage.AddExternalStorageShortcutFragment
import me.zhanghai.android.files.storage.AddLanSmbServerActivity
import me.zhanghai.android.files.storage.DeviceStorage
import me.zhanghai.android.files.storage.DocumentTree
import me.zhanghai.android.files.storage.EditFtpServerActivity
import me.zhanghai.android.files.storage.EditFtpServerFragment
import me.zhanghai.android.files.storage.EditSftpServerActivity
import me.zhanghai.android.files.storage.EditSftpServerFragment
import me.zhanghai.android.files.storage.EditWebDavServerActivity
import me.zhanghai.android.files.storage.EditWebDavServerFragment
import me.zhanghai.android.files.storage.ExternalStorageShortcut
import me.zhanghai.android.files.storage.FileSystemRoot
import me.zhanghai.android.files.storage.FtpServer
import me.zhanghai.android.files.storage.PrimaryStorageVolume
import me.zhanghai.android.files.storage.SftpServer
import me.zhanghai.android.files.storage.SmbServer
import me.zhanghai.android.files.storage.Storage
import me.zhanghai.android.files.storage.StorageVolumeListLiveData
import me.zhanghai.android.files.storage.WebDavServer
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.supportsExternalStorageManager
import me.zhanghai.android.files.util.valueCompat
import android.os.storage.StorageVolume
import me.zhanghai.android.files.util.isMounted

/** Internal storage, SD card, servers and picked folders, as the side panel and Home show them. */
object MixStorages {
    class Item(
        val id: String, val name: String, val place: String, @DrawableRes val icon: Int, val tile: Int, val detail: String, val network: Boolean,
        val storage: Storage?,
    ) {
        /** Only for storages on the phone; slow, so ask for it in the background. */
        val linux: String? get() = place.takeIf { it.startsWith("/") }
        fun space(): MixStorage.Space? = linux?.let { p -> MixStorage.space(Paths.get(if (p == "/") "/system" else p)) }
    }

    private const val TEAL = 0xFF37A3B2.toInt()

    fun all(c: Context): List<Item> {
        val out = ArrayList<Item>()
        for (s in Settings.STORAGES.valueCompat) {
            if (!s.isVisible) continue
            val id = "st:" + s.id
            val place = runCatching { s.path?.let { MixPlace.of(it) } }.getOrNull().orEmpty()
            val name = MixStorage.nameOf(s.getName(c), runCatching { s.path }.getOrNull())
            out += when (s) {
                is PrimaryStorageVolume -> Item(id, name, place, if (MixSkin.current.tiles) R.drawable.mix_ic_phone_android else R.drawable.mix_ic_sd_card, TEAL, s.description, false, s)
                is FileSystemRoot -> Item(id, name, place, if (MixSkin.current.tiles) R.drawable.mix_ic_tag else R.drawable.mix_ic_phone_root, TEAL, "", false, s)
                is DeviceStorage -> Item(id, name, place, R.drawable.mix_ic_storage, TEAL, s.description, false, s)
                is SmbServer -> Item(id, name, place, R.drawable.mix_ic_lan, 0xFF6C86A8.toInt(), s.description, true, s)
                is FtpServer -> Item(id, name, place, R.drawable.mix_ic_computer, 0xFF6C86A8.toInt(), s.description, true, s)
                is SftpServer -> Item(id, name, place, R.drawable.mix_ic_lock, 0xFF6C86A8.toInt(), s.description, true, s)
                is WebDavServer -> Item(id, name, place, R.drawable.mix_ic_web, 0xFF6C86A8.toInt(), s.description, true, s)
                is DocumentTree -> {
                    val a = s.uri.value.authority.orEmpty()
                    val cloud = !a.startsWith("com.android.")
                    Item(id, name, place, if (cloud) R.drawable.mix_ic_cloud else R.drawable.mix_ic_usb, 0xFF4E9FD1.toInt(), if (cloud) source(c, a, s) else a, true, s)
                }
                is ExternalStorageShortcut -> Item(id, name, place, R.drawable.mix_ic_folder, TEAL, s.description, false, s)
                else -> Item(id, name, place, R.drawable.mix_ic_folder, TEAL, s.description, true, s)
            }
        }
        if (Environment::class.supportsExternalStorageManager()) {
            val at = out.indexOfLast { it.storage is DeviceStorage && it.place != "/" } + 1
            StorageVolumeListLiveData.valueCompat.filter { !it.isPrimaryCompat && it.isMounted }.forEachIndexed { i, v: StorageVolume ->
                val path = v.pathCompat
                out.add((at + i).coerceAtMost(out.size), Item("vol:$path", v.getDescriptionCompat(c), path, R.drawable.mix_ic_sd_card, TEAL, path, false, null))
            }
        }
        // like MiXplorer: phone, SD card, Root, then clouds and servers
        fun rank(i: Item) = when {
            i.network -> 3
            i.place == "/" -> 2
            i.storage is PrimaryStorageVolume -> 0
            else -> 1
        }
        return out.sortedBy { rank(it) }
    }

    /** Second line of a cloud: the app it comes from. */
    private fun source(c: Context, authority: String, s: DocumentTree): String {
        val label = runCatching { c.packageManager.resolveContentProvider(authority, 0)?.applicationInfo?.loadLabel(c.packageManager)?.toString() }.getOrNull()
        val rest = runCatching { android.provider.DocumentsContract.getTreeDocumentId(s.uri.value) }.getOrNull().orEmpty().takeIf { it.length < 60 && !it.contains('=') }
        return listOfNotNull(label ?: authority, rest?.trimEnd('/')?.ifEmpty { null }).joinToString("  ")
    }

    fun open(s: MixFragment, item: Item, tab: Boolean = false) {
        if (item.place.isEmpty()) {
            item.storage?.createIntent()?.let { MixWindows.launch(s.ctx, it) }
        } else if (tab) {
            s.closeSide()
            s.addTab(item.place)
        } else {
            s.go(item.place)
        }
    }

    fun treeArgs(@Suppress("UNUSED_PARAMETER") i: Intent) = Unit

    private fun shortcut(title: Int, uri: android.net.Uri) = AddExternalStorageShortcutActivity::class.createIntent()
        .putArgs(AddExternalStorageShortcutFragment.Args(title, uri.asExternalStorageUri()))

    /** "Add storage" */
    fun addWindow(c: Context) {
        MixDialog(c, "Add storage").apply {
            fun add(t: String, icon: Int, i: Intent) = row(t, null, icon) {
                dismiss()
                MixWindows.launch(c, i)
            }
            add("Document provider (USB, cloud apps, RSAF)…", R.drawable.mix_ic_usb, AddDocumentTreeActivity::class.createIntent())
            add("LAN (Samba)", R.drawable.mix_ic_lan, AddLanSmbServerActivity::class.createIntent())
            add("FTP(S,ES)", R.drawable.mix_ic_computer, EditFtpServerActivity::class.createIntent().putArgs(EditFtpServerFragment.Args()))
            add("SFTP", R.drawable.mix_ic_lock, EditSftpServerActivity::class.createIntent().putArgs(EditSftpServerFragment.Args()))
            add("WebDav", R.drawable.mix_ic_web, EditWebDavServerActivity::class.createIntent().putArgs(EditWebDavServerFragment.Args()))
            if (Build.VERSION.SDK_INT >= 30) {
                add("…/Android/data", R.drawable.mix_ic_folder, shortcut(R.string.storage_add_storage_android_data, ExternalStorageProviderHacks.DOCUMENT_URI_ANDROID_DATA))
                add("…/Android/obb", R.drawable.mix_ic_folder, shortcut(R.string.storage_add_storage_android_obb, ExternalStorageProviderHacks.DOCUMENT_URI_ANDROID_OBB))
            }
            text("Google Drive, Mega, Dropbox and others: set them up in RSAF or their own app, then add them with the first line.", mc(C.DIM), 11f)
            show()
        }
    }
}

/** Which device a folder is on (/proc/mounts). */
object MixMounts {
    class Mount(val device: String, val point: String, val type: String)

    fun of(path: String): Mount? = runCatching {
        File("/proc/self/mounts").readLines().mapNotNull { l ->
            val p = l.split(' ')
            if (p.size < 3) null else Mount(p[0], p[1].replace("\\040", " "), p[2])
        }.filter { path == it.point || path.startsWith(it.point.trimEnd('/') + "/") }.maxByOrNull { it.point.length }
    }.getOrNull()
}

/** Files that always stay on top of their folder. */
object MixPins {
    private var cache: HashSet<String>? = null
    val all: Set<String> get() = cache ?: MixPrefs.str("pins").split('\n').filter { it.isNotEmpty() }.toHashSet().also { cache = it }
    fun has(path: String) = path in all
    fun toggle(path: String) {
        val s = HashSet(all)
        if (!s.remove(path)) s.add(path)
        cache = s
        MixPrefs.putStr("pins", s.joinToString("\n"))
    }
}
