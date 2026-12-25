package me.zhanghai.android.files.mix69

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.file.icon
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.filelist.name

/** Symbols for files and folders, plain (one colour) or on coloured squares, depending on the skin. */
object MixIcons {
    private class Look(@DrawableRes val icon: Int, val tile: Int)

    private fun look(type: MimeTypeIcon): Look? = when (type) {
        MimeTypeIcon.APK -> Look(R.drawable.mix_ic_android, 0xFF4256A8.toInt())
        MimeTypeIcon.ARCHIVE -> Look(R.drawable.mix_ic_inventory_2, 0xFF5BA7E8.toInt())
        MimeTypeIcon.AUDIO -> Look(R.drawable.mix_ic_music_note, 0xFFF9A62B.toInt())
        MimeTypeIcon.CODE -> Look(R.drawable.mix_ic_code, 0xFF7A6FD0.toInt())
        MimeTypeIcon.DOCUMENT, MimeTypeIcon.TEXT, MimeTypeIcon.WORD -> Look(R.drawable.mix_ic_notes_doc, 0xFFAD9C7A.toInt())
        MimeTypeIcon.EBOOK -> Look(R.drawable.mix_ic_menu_book, 0xFF8E6E53.toInt())
        MimeTypeIcon.FONT -> Look(R.drawable.mix_ic_text_format, 0xFF607D8B.toInt())
        MimeTypeIcon.IMAGE -> Look(R.drawable.mix_ic_image, 0xFF16B8B0.toInt())
        MimeTypeIcon.PDF -> Look(R.drawable.mix_ic_picture_as_pdf, 0xFFD9534F.toInt())
        MimeTypeIcon.SPREADSHEET, MimeTypeIcon.EXCEL -> Look(R.drawable.mix_ic_table_chart, 0xFF4FA060.toInt())
        MimeTypeIcon.PRESENTATION, MimeTypeIcon.POWERPOINT -> Look(R.drawable.mix_ic_slideshow, 0xFFE08A3C.toInt())
        MimeTypeIcon.VIDEO -> Look(R.drawable.mix_ic_play_arrow, 0xFFE25353.toInt())
        else -> null
    }

    /** [dim] = hidden files are a little darker. */
    fun of(context: Context, f: FileItem): Drawable {
        val dim = f.isHidden
        val skin = MixSkin.current
        if (f.attributes.isDirectory) {
            return if (skin.tiles) tile(context, R.drawable.mix_ic_folder, faded(folderTile(), dim), faded(skin[C.FOLDER], dim), .60f)
            else context.mixIcon(R.drawable.mix_ic_folder, faded(skin[C.FOLDER], dim))
        }
        val ext = f.name.substringAfterLast('.', "")
        val look = when (ext.lowercase()) {
            "db", "sqlite", "sqlite3" -> Look(R.drawable.mix_ic_storage, 0xFF5D7F99.toInt())
            else -> look(f.mimeType.icon)
        }
        if (look == null) {
            // other types show their letters, e.g. "SRT"
            val letters = ext.takeIf { it.length in 1..4 }?.uppercase()
            if (letters != null) return Letters(letters, faded(if (skin.tiles) 0xFF8A97A8.toInt() else skin[C.FILE], dim), if (skin.tiles) 0xFFFFFFFF.toInt() else skin[C.BG], context.dp(5).toFloat())
            return if (skin.tiles) tile(context, R.drawable.mix_ic_insert_drive_file, faded(0xFF8A97A8.toInt(), dim), 0xE6FFFFFF.toInt(), .6f)
            else context.mixIcon(R.drawable.mix_ic_insert_drive_file, faded(skin[C.FILE], dim))
        }
        return if (skin.tiles) tile(context, look.icon, faded(look.tile, dim), 0xE6FFFFFF.toInt(), .62f) else context.mixIcon(look.icon, faded(skin[C.FILE], dim))
    }

    private fun folderTile() = MixSkin.mix(mc(C.FOLDER), mc(C.BG), .12f)

    fun faded(color: Int, dim: Boolean): Int = if (dim) ColorUtils.blendARGB(mc(C.BG), color, .78f) else color

    /** Glyph on a rounded square. */
    fun tile(context: Context, @DrawableRes icon: Int, tile: Int, glyph: Int, part: Float, corner: Int = 7): Drawable {
        val bg = GradientDrawable().apply {
            setColor(tile)
            cornerRadius = context.dp(corner).toFloat()
        }
        return object : LayerDrawable(arrayOf(bg, context.mixIcon(icon, glyph))) {
            override fun onBoundsChange(bounds: Rect) {
                val px = (bounds.width() * (1 - part) / 2).toInt()
                val py = (bounds.height() * (1 - part) / 2).toInt()
                setLayerInset(1, px, py, px, py)
                super.onBoundsChange(bounds)
            }

            override fun getIntrinsicWidth() = -1
            override fun getIntrinsicHeight() = -1
        }
    }

    /** What is inside a folder, small at its corner; on a dark square so that it can be seen on the folder, on a bright one in Gallery. */
    fun sign(context: Context, @DrawableRes icon: Int, gallery: Boolean): Drawable = when {
        MixSkin.current.tiles -> context.mixIcon(icon, 0xFFE25353.toInt())
        gallery -> tile(context, icon, mc(C.ACCENT), mc(C.BG), .8f, 3)
        else -> tile(context, icon, mc(C.BG), mc(C.ACCENT), .84f, 3)
    }

    /** Symbol for side panel / Home: plain or on a square. */
    fun place(context: Context, @DrawableRes icon: Int, tile: Int): Drawable =
        if (MixSkin.current.tiles) tile(context, icon, tile, 0xE6FFFFFF.toInt(), .60f) else context.mixIcon(icon, mc(C.ACCENT))

    /** The letters of a file type on a small square. */
    private class Letters(private val text: String, bg: Int, fg: Int, private val r: Float) : Drawable() {
        private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
        private val front = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            canvas.drawRoundRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), r, r, back)
            front.textSize = b.height() * .42f
            val w = front.measureText(text)
            if (w > b.width() * .84f) front.textSize *= b.width() * .84f / w
            canvas.drawText(text, b.exactCenterX(), b.exactCenterY() - (front.ascent() + front.descent()) / 2, front)
        }

        override fun setAlpha(alpha: Int) {
            back.alpha = alpha
            front.alpha = alpha
        }

        override fun setColorFilter(filter: ColorFilter?) {
            back.colorFilter = filter
        }

        @Deprecated("")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    fun isApk(f: FileItem) = f.mimeType.isApk
    fun name(p: Path) = p.name
}
