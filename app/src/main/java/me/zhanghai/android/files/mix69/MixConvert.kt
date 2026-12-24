package me.zhanghai.android.files.mix69

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java8.nio.file.Paths
import java.io.File
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.mod69.Mod69Bin

/** Action menu > Convert: pictures to JPG, PNG or WEBP, and smaller if wanted. */
object MixConvert {
    fun show(s: MixFragment, files: List<FileItem>) {
        val c = s.ctx
        MixDialog(c, "Convert").apply {
            text(MixFormat.items(files.size), mc(C.DIM), 12f, top = 0f)
            text("To", bold = true)
            val type = MixRadioGroup(c, listOf("JPG", "PNG", "WEBP"), MixPrefs.str("convert_to", "0").toIntOrNull() ?: 0)
            add(type)
            val quality = MixField(c, "Quality (1 - 100)", MixPrefs.str("convert_quality", "90"), number = true)
            val side = MixField(c, "Longest side in pixels (empty = as it is)", "", number = true)
            add(quality, top = 6f)
            add(side, top = 6f)
            var away = false
            check("Delete the old files afterwards", false, "They go to the recycle bin", left = true) { away = it }
            button("Cancel")
            button("Convert") {
                MixPrefs.putStr("convert_to", type.selected.toString())
                MixPrefs.putStr("convert_quality", quality.value)
                val q = quality.value.toIntOrNull()?.coerceIn(1, 100) ?: 90
                val max = side.value.toIntOrNull()?.takeIf { it > 15 }
                s.pane?.clearMarks()
                s.say("Converting…")
                MixStat.load({
                    var n = 0
                    val done = ArrayList<java8.nio.file.Path>()
                    for (f in files) {
                        runCatching { one(File(f.path.toString()), type.selected, q, max) }.onSuccess {
                            n++
                            if (it) done.add(f.path)
                        }
                    }
                    MixStat.ui { if (away && done.isNotEmpty()) Mod69Bin.moveToBin(done, c.applicationContext) }
                    n
                }) { n -> s.say("${n ?: 0} of ${files.size} converted") }
            }
            show()
        }
    }

    /** @return true when a new file stands next to the old one */
    private fun one(f: File, type: Int, q: Int, max: Int?): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        check(o.outWidth > 0)
        val big = maxOf(o.outWidth, o.outHeight)
        val p = BitmapFactory.Options()
        if (max != null) {
            p.inSampleSize = 1
            while (big / (p.inSampleSize * 2) >= max) p.inSampleSize *= 2
        }
        var b = BitmapFactory.decodeFile(f.path, p)!!
        val m = Matrix()
        when (runCatching { ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
            6 -> m.postRotate(90f)
            3 -> m.postRotate(180f)
            8 -> m.postRotate(270f)
        }
        val now = maxOf(b.width, b.height)
        if (max != null && now > max) m.postScale(max.toFloat() / now, max.toFloat() / now)
        if (!m.isIdentity) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        val ext = listOf("jpg", "png", "webp")[type]
        var out = File(f.parentFile, f.nameWithoutExtension + "." + ext)
        var i = 1
        while (out.exists()) out = File(f.parentFile, "${f.nameWithoutExtension} (${i++}).$ext")
        @Suppress("DEPRECATION")
        val format = when (type) {
            0 -> Bitmap.CompressFormat.JPEG
            1 -> Bitmap.CompressFormat.PNG
            else -> if (Build.VERSION.SDK_INT >= 30) (if (q == 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY) else Bitmap.CompressFormat.WEBP
        }
        if (type == 0 && b.hasAlpha()) b = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { x ->
            android.graphics.Canvas(x).apply { drawColor(0xFFFFFFFF.toInt()); drawBitmap(b, 0f, 0f, null) }
        }
        out.outputStream().buffered().use { check(b.compress(format, q, it)) }
        out.setLastModified(f.lastModified())
        return true
    }

    @Suppress("unused")
    private val keep = listOf<Any>(Paths::class, FileItem::name)
}
