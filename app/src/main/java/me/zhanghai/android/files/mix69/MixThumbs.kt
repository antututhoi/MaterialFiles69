package me.zhanghai.android.files.mix69

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java8.nio.file.Path
import java8.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.runBlocking
import me.zhanghai.android.files.app.application

/**
 * The small pictures of the list. They are made once and then kept twice: in memory (shown at once, without a gap)
 * and as small files in the app's cache (still there after the app was closed; cloud files are not downloaded again).
 */
object MixThumbs {
    class Thumb(val bitmap: Bitmap, val animated: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val memory = object : LruCache<String, Thumb>((Runtime.getRuntime().maxMemory() / 5).coerceIn(24L shl 20, 160L shl 20).toInt()) {
        override fun sizeOf(key: String, value: Thumb) = value.bitmap.allocationByteCount
    }

    /** no picture possible (broken file, no access): not asked again until "Refresh" */
    private val failed = ConcurrentHashMap.newKeySet<String>()

    /** the newest request first, so the rows on screen fill first */
    private fun pool(n: Int) = ThreadPoolExecutor(n, n, 8, TimeUnit.SECONDS, object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = super.offerFirst(e)
    }).apply { allowCoreThreadTimeOut(true) }

    private val saved = pool(2)
    private val near = pool(4)
    private val far = pool(5)

    private val folder: File by lazy { File(application.cacheDir, "mix_thumbs").apply { mkdirs() } }

    fun key(path: Path, time: Long, px: Int) = "${MixPlace.of(path)}|$time|$px"

    fun cached(key: String): Thumb? = memory.get(key)
    fun hasFailed(key: String) = key in failed

    /** After "Refresh": files that gave no picture get another chance. */
    fun retry() = failed.clear()

    /**
     * @param remote the file is not on the phone (own queue, so a slow cloud never holds up the phone's pictures)
     * @param wanted asked right before the work starts: is the row still on screen?
     * @param data the file, read in the background; null = there is no picture
     * @param done on the main thread; null = no picture
     */
    fun load(key: String, px: Int, remote: Boolean, wanted: () -> Boolean, data: () -> Pair<Path, BasicFileAttributes>?, done: (Thumb?) -> Unit) {
        memory.get(key)?.let {
            done(it)
            return
        }
        if (key in failed) {
            done(null)
            return
        }
        saved.execute {
            if (!wanted()) return@execute
            val t = memory.get(key) ?: read(key)
            if (t != null) {
                main.post { done(t) }
                return@execute
            }
            (if (remote) far else near).execute work@{
                if (!wanted()) return@work
                val new = memory.get(key) ?: runCatching { data()?.let { make(key, it, px) } }
                    .onFailure { android.util.Log.w("Mix69", "thumbnail: ${it.message}") }.getOrNull()
                if (new == null) failed.add(key)
                main.post { done(new) }
            }
        }
    }

    // ------------------------------------------------------------------ making

    private fun make(key: String, data: Pair<Path, BasicFileAttributes>, px: Int): Thumb? {
        val request = ImageRequest.Builder(application).data(data).size(px, px).scale(Scale.FILL).precision(Precision.INEXACT)
            .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
        val result = runBlocking { application.imageLoader.execute(request) }
        val drawable = (result as? SuccessResult)?.drawable ?: return null
        val animated = drawable is Animatable
        val bitmap = small(drawable, px) ?: return null
        val t = Thumb(bitmap, animated)
        memory.put(key, t)
        write(key, t)
        return t
    }

    /** Big pictures are made as small as the row needs: more of them fit into memory. */
    private fun small(d: Drawable, px: Int): Bitmap? {
        val from = (d as? BitmapDrawable)?.bitmap
        val w = from?.width ?: d.intrinsicWidth
        val h = from?.height ?: d.intrinsicHeight
        if (w <= 0 || h <= 0) return null
        var f = maxOf(px.toFloat() / w, px.toFloat() / h).coerceAtMost(1f)
        // very long pictures: the long side stays limited
        f = f.coerceAtMost(px * 3f / maxOf(w, h)).coerceAtMost(1f)
        val nw = (w * f).toInt().coerceAtLeast(1)
        val nh = (h * f).toInt().coerceAtLeast(1)
        if (from != null) {
            if (from.config == Bitmap.Config.ARGB_8888 && nw >= w * .9f) return from
            // half by half looks better than one big step
            var b: Bitmap = from
            while (b.width / 2 >= nw && b.height / 2 >= nh && b.width / 2 > 0) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
            return if (b.width == nw && b.height == nh) b else Bitmap.createScaledBitmap(b, nw, nh, true)
        }
        val b = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, nw, nh)
        d.draw(Canvas(b))
        return b
    }

    // ------------------------------------------------------------------ files

    private fun name(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun read(key: String): Thumb? = runCatching {
        val n = name(key)
        var animated = false
        var f = File(folder, n)
        if (!f.exists()) {
            f = File(folder, "$n.a")
            animated = true
        }
        if (!f.exists()) return null
        val b = BitmapFactory.decodeFile(f.path)
        if (b == null) {
            f.delete()
            return null
        }
        // used lately = kept longer
        if (System.currentTimeMillis() - f.lastModified() > 86_400_000L) f.setLastModified(System.currentTimeMillis())
        Thumb(b, animated).also { memory.put(key, it) }
    }.getOrNull()

    private val written = AtomicInteger()

    private fun write(key: String, t: Thumb) {
        runCatching {
            if (!folder.isDirectory) folder.mkdirs()
            val part = File.createTempFile("new", ".part", folder)
            val ok = part.outputStream().use {
                if (t.bitmap.hasAlpha()) t.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) else t.bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)
            }
            if (!ok || !part.renameTo(File(folder, name(key) + if (t.animated) ".a" else ""))) part.delete()
            if (written.incrementAndGet() % 400 == 1) trim()
        }
    }

    private const val LIMIT = 300L shl 20

    /** Not more than 300 MiB; the ones not looked at for the longest time go first. */
    private fun trim() {
        val old = System.currentTimeMillis() - 3_600_000L
        val all = folder.listFiles().orEmpty().filter { if (it.name.endsWith(".part") && it.lastModified() < old) !it.delete() else true }
        var size = all.sumOf { it.length() }
        if (size <= LIMIT) return
        for (f in all.sortedBy { it.lastModified() }) {
            if (size <= LIMIT * 8 / 10) break
            size -= f.length()
            f.delete()
        }
    }

    fun clear() {
        memory.evictAll()
        failed.clear()
        MixStat.background { folder.listFiles()?.forEach { it.delete() } }
    }
}

/** The last seen content of the folders: going back shows it at once while the folder is read again. */
object MixLists {
    private const val MANY = 60_000
    private val lists = LinkedHashMap<String, List<me.zhanghai.android.files.file.FileItem>>(32, .75f, true)

    fun get(place: String): List<me.zhanghai.android.files.file.FileItem>? = lists[place]

    fun put(place: String, files: List<me.zhanghai.android.files.file.FileItem>) {
        lists[place] = files
        // the most recent folders, as long as they are not too big together
        var n = 0
        val keep = lists.keys.reversed().takeWhile { k -> n += lists[k]?.size ?: 0; n <= MANY }.take(40).toSet()
        lists.keys.retainAll(keep + place)
    }
}
