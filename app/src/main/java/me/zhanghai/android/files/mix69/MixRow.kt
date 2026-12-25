package me.zhanghai.android.files.mix69

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.TextView
import coil.dispose
import kotlin.math.max

/**
 * One file / folder of the list. The same view draws all seven view modes, so changing the mode only lays it out again.
 */
class MixRow(context: Context) : ViewGroup(context) {
    var mode = MixMode.DETAILED
        private set
    private var bound = false

    /** folder / file symbol, or the coloured square behind it */
    val icon = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    val thumb = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }

    /** small picture at the corner of a folder */
    val badge = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }

    /** the sign on a video is smaller than the picture on a folder */
    var smallBadge = false
        set(v) {
            if (field != v) requestLayout()
            field = v
        }

    // ---- which picture is in this row (see MixAdapter)
    /** the picture that should come; read by the background work too */
    @Volatile var want: String? = null
    @Volatile var folderWant: String? = null

    /** the picture that is there */
    var pictureKey: String? = null
    var shown: String? = null
    var shownMode: MixMode? = null

    /** Back to the plain symbol. */
    fun plain() {
        pictureKey = null
        icon.visibility = VISIBLE
        for (v in listOf(thumb, badge)) {
            v.dispose()
            v.setImageDrawable(null)
            v.visibility = GONE
        }
    }

    /** link arrow */
    val mark = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    /** small flag: this folder is in the bookmarks */
    val flag = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = GONE
    }
    val play = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    val name: TextView = context.mixText("", 14f, mc(C.TEXT), true)
    val detail: TextView = context.mixText("", 11f, mc(C.DIM))
    val side: TextView = context.mixText("", 11f, mc(C.DIM)).apply { gravity = Gravity.END }

    /** middle column of the Columned mode */
    val middle: TextView = context.mixText("", 11f, mc(C.DIM)).apply { gravity = Gravity.END }

    private val line = Paint().apply { color = mc(C.LINE) }
    private var drawLine = false
    private val select = ColorDrawable(mc(C.SELECT))
    private val pressed = pressBg()

    init {
        setWillNotDraw(false)
        for (v in listOf(icon, thumb, badge, mark, flag, play, name, detail, middle, side)) addView(v)
        background = pressed
    }

    private val s get() = MixPrefs.rowScale / 100f
    private fun d(v: Float) = dp(v * s)

    /** two fingers sideways in the plain lists: bigger symbols and pictures */
    private var listScale = 1f

    override fun setSelected(selected: Boolean) {
        val was = isSelected
        super.setSelected(selected)
        if (was != selected) background = if (selected) select else pressBg()
    }

    /** Round corners for pictures. */
    private fun round(v: View, r: Float) {
        v.clipToOutline = r > 0
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, r)
        }
    }

    private var sizes = ""

    fun applyMode(m: MixMode) {
        val now = "${MixPrefs.textScale} ${MixPrefs.nameScale} ${MixPrefs.iconScale} ${MixPrefs.rowScale} ${MixPrefs.fullNames}"
        if (bound && m == mode && now == sizes) return
        bound = true
        mode = m
        sizes = now
        // two fingers up / down: size of the names; the small texts follow a little
        val more = MixPrefs.nameScale / 100f
        val scale = MixPrefs.textScale / 100f * more
        listScale = if (m == MixMode.DETAILED || m == MixMode.COMPACT || m == MixMode.COLUMNED) MixPrefs.iconScale / 100f else 1f
        fun size(v: TextView, sp: Float) = v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale)
        val full = MixPrefs.fullNames
        name.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        name.setBackgroundColor(0)
        name.setPadding(0, 0, 0, 0)
        fun lines(n: Int) {
            name.isSingleLine = n == 1
            name.maxLines = n
            name.ellipsize = if (n == 1) TextUtils.TruncateAt.MIDDLE else TextUtils.TruncateAt.END
        }
        detail.visibility = GONE
        side.visibility = GONE
        middle.visibility = GONE
        drawLine = false
        when (m) {
            MixMode.DETAILED -> {
                size(name, 14f)
                lines(if (full) 5 else 1)
                detail.visibility = VISIBLE
                side.visibility = VISIBLE
                drawLine = MixSkin.current.isLight
            }
            MixMode.COMPACT -> {
                size(name, 13.5f)
                lines(if (full) 5 else 1)
                side.visibility = VISIBLE
                drawLine = MixSkin.current.isLight
            }
            MixMode.COLUMNED -> {
                size(name, 13.5f)
                lines(if (full) 5 else 1)
                side.visibility = VISIBLE
                middle.visibility = VISIBLE
                drawLine = MixSkin.current.isLight
            }
            MixMode.WRAPPED -> {
                size(name, 12.5f)
                lines(2)
                detail.visibility = VISIBLE
                drawLine = MixSkin.current.isLight
            }
            MixMode.MINIMAL -> {
                size(name, 13f)
                lines(if (full) 5 else 1)
            }
            MixMode.GRID -> {
                size(name, 11.5f)
                lines(if (full) 3 else 2)
                name.gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            }
            MixMode.GALLERY -> {
                size(name, 11f)
                lines(1)
                name.gravity = Gravity.CENTER
                name.setBackgroundColor(0x99000000.toInt())
                name.setPadding(dp(4), dp(2), dp(4), dp(2))
            }
        }
        requestLayout()
    }

    // ---- sizes of the picture box per mode
    private fun box(width: Int): Int = when (mode) {
        MixMode.DETAILED -> d(37f * listScale)
        MixMode.COMPACT, MixMode.COLUMNED -> d(29f * listScale)
        MixMode.WRAPPED -> d(27f)
        MixMode.MINIMAL -> d(21f)
        MixMode.GRID -> width - d(20f)
        MixMode.GALLERY -> width - 2
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val b = box(w)
        fun exact(v: View, ww: Int, hh: Int) = v.measure(
            MeasureSpec.makeMeasureSpec(ww.coerceAtLeast(0), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(hh.coerceAtLeast(0), MeasureSpec.EXACTLY),
        )
        fun text(v: View, ww: Int) = v.measure(
            MeasureSpec.makeMeasureSpec(ww.coerceAtLeast(0), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        fun textExact(v: View, ww: Int) = v.measure(
            MeasureSpec.makeMeasureSpec(ww.coerceAtLeast(0), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        exact(thumb, b, b)
        val small = (b * .5f).toInt()
        val sign = if (smallBadge) (b * .36f).toInt().coerceAtMost(dp(24)) else small
        exact(badge, sign, sign)
        exact(mark, small, small)
        val fl = (b * .36f).toInt().coerceAtMost(dp(20))
        exact(flag, fl, fl)
        val h: Int
        when (mode) {
            MixMode.DETAILED -> {
                exact(icon, b, b)
                text(side, w / 3)
                val left = d(12f) + b + d(12f)
                textExact(name, w - left - d(10f))
                text(detail, w - left - d(16f) - side.measuredWidth)
                h = max(max(d(53f), b + d(14f)), name.measuredHeight + dp(3) + detail.measuredHeight + d(16f))
            }
            MixMode.COMPACT -> {
                exact(icon, b, b)
                text(side, w / 2)
                val left = d(12f) + b + d(12f)
                textExact(name, w - left - d(18f) - side.measuredWidth)
                h = max(max(d(42f), b + d(10f)), name.measuredHeight + d(16f))
            }
            MixMode.COLUMNED -> {
                exact(icon, b, b)
                val sw = dp(66f * MixPrefs.textScale / 100f * MixPrefs.nameScale / 100f)
                val mw = dp(82f * MixPrefs.textScale / 100f * MixPrefs.nameScale / 100f)
                textExact(side, sw)
                textExact(middle, mw)
                val left = d(12f) + b + d(11f)
                textExact(name, w - left - d(14f) - sw - mw)
                h = max(max(d(42f), b + d(10f)), name.measuredHeight + d(16f))
            }
            MixMode.WRAPPED -> {
                exact(icon, b, b)
                textExact(name, w - d(10f) - b - d(9f) - d(6f))
                text(detail, w - d(16f))
                h = max(b, name.measuredHeight) + dp(3) + detail.measuredHeight + d(15f)
            }
            MixMode.MINIMAL -> {
                exact(icon, b, b)
                textExact(name, w - d(14f) - b - d(12f) - d(10f))
                h = max(d(33f), name.measuredHeight + d(11f))
            }
            MixMode.GRID -> {
                exact(icon, b, b)
                textExact(name, w - d(6f))
                h = d(9f) + b + d(5f) + name.measuredHeight + d(9f)
            }
            MixMode.GALLERY -> {
                val i = (b * .74f).toInt()
                exact(icon, i, i)
                textExact(name, b)
                h = b + 2
            }
        }
        val p = (b * .34f).toInt().coerceIn(dp(14), dp(40))
        exact(play, p, p)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, bo: Int) {
        val w = r - l
        val h = bo - t
        val b = box(w)
        fun at(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        fun corner(x: Int, y: Int, out: Int) {
            at(badge, x + b - badge.measuredWidth + out, y + b - badge.measuredHeight + out)
            at(mark, x + b - mark.measuredWidth + out, y + b - mark.measuredHeight + out)
        }
        val radius = when (mode) {
            MixMode.GALLERY -> 0f
            MixMode.GRID -> d(8f).toFloat()
            else -> d(5f).toFloat()
        }
        if (thumb.tag != radius) {
            thumb.tag = radius
            round(thumb, radius)
            round(badge, dp(2).toFloat())
        }
        when (mode) {
            MixMode.DETAILED -> {
                val x = d(12f)
                val y = (h - b) / 2
                at(icon, x, y)
                at(thumb, x, y)
                corner(x, y, d(3f))
                val left = x + b + d(12f)
                val th = name.measuredHeight + dp(3) + detail.measuredHeight
                val top = (h - th) / 2
                at(name, left, top)
                at(detail, left, top + name.measuredHeight + dp(3))
                at(side, w - d(10f) - side.measuredWidth, top + name.measuredHeight + dp(3) + detail.measuredHeight - side.measuredHeight)
            }
            MixMode.COMPACT, MixMode.COLUMNED -> {
                val x = d(12f)
                val y = (h - b) / 2
                at(icon, x, y)
                at(thumb, x, y)
                corner(x, y, d(3f))
                at(name, x + b + d(if (mode == MixMode.COMPACT) 12f else 11f), (h - name.measuredHeight) / 2)
                at(side, w - d(10f) - side.measuredWidth, (h - side.measuredHeight) / 2)
                if (mode == MixMode.COLUMNED) at(middle, w - d(10f) - side.measuredWidth - middle.measuredWidth, (h - middle.measuredHeight) / 2)
            }
            MixMode.WRAPPED -> {
                val x = d(10f)
                val top = d(7f)
                val hh = max(b, name.measuredHeight)
                at(icon, x, top + (hh - b) / 2)
                at(thumb, x, top + (hh - b) / 2)
                corner(x, top + (hh - b) / 2, d(3f))
                at(name, x + b + d(9f), top + (hh - name.measuredHeight) / 2)
                at(detail, x, top + hh + dp(3))
            }
            MixMode.MINIMAL -> {
                val x = d(14f)
                at(icon, x, (h - b) / 2)
                at(thumb, x, (h - b) / 2)
                corner(x, (h - b) / 2, d(2f))
                at(name, x + b + d(12f), (h - name.measuredHeight) / 2)
            }
            MixMode.GRID -> {
                val x = (w - b) / 2
                val y = d(9f)
                at(icon, x, y)
                at(thumb, x, y)
                corner(x, y, 0)
                at(name, (w - name.measuredWidth) / 2, y + b + d(5f))
            }
            MixMode.GALLERY -> {
                at(icon, 1 + (b - icon.measuredWidth) / 2, (1 + (b - icon.measuredHeight - name.measuredHeight) / 2).coerceAtLeast(1))
                at(thumb, 1, 1)
                // on a folder cover the sign sits in the name line, like on a label
                if (smallBadge) corner(1, 1, -((name.measuredHeight - badge.measuredHeight) / 2).coerceAtLeast(dp(1))) else corner(1, 1 - name.measuredHeight, -dp(3))
                at(name, 1, 1 + b - name.measuredHeight)
            }
        }
        at(flag, thumb.left + b - flag.measuredWidth, thumb.top)
        at(play, thumb.left + (b - play.measuredWidth) / 2, thumb.top + (b - play.measuredHeight) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (drawLine && !isSelected) {
            val x = if (mode == MixMode.WRAPPED) 0f else name.left.toFloat()
            canvas.drawRect(x, height - 1f, width.toFloat(), height.toFloat(), line)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        // pictures cover the row, so a selected tile gets the colour on top
        if (isSelected && (mode == MixMode.GALLERY || mode == MixMode.GRID)) {
            canvas.drawColor(mc(C.SELECT) and 0x00FFFFFF or 0x88000000.toInt())
        }
    }

    override fun generateDefaultLayoutParams(): LayoutParams = LayoutParams(WRAP, WRAP)
}

/** Header of a section: grey strip with a name and how many things follow. */
class MixHead(context: Context) : ViewGroup(context) {
    val title = context.mixText("", 12f, mc(C.SECTION_TEXT), true)
    val count = context.mixText("", 11f, mc(C.SECTION_TEXT), true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(2), dp(8), dp(2))
        background = GradientDrawable().apply { setColor(MixSkin.mix(mc(C.SECTION_TEXT), mc(C.SECTION), .15f)) }
    }

    init {
        setBackgroundColor(mc(C.SECTION))
        addView(title)
        addView(count)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        count.measure(any, any)
        title.measure(MeasureSpec.makeMeasureSpec(w - dp(48) - count.measuredWidth, MeasureSpec.AT_MOST), any)
        setMeasuredDimension(w, max(dp(29), title.measuredHeight + dp(10)))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val h = b - t
        title.layout(dp(24), (h - title.measuredHeight) / 2, dp(24) + title.measuredWidth, (h + title.measuredHeight) / 2)
        count.layout(r - l - dp(12) - count.measuredWidth, (h - count.measuredHeight) / 2, r - l - dp(12), (h + count.measuredHeight) / 2)
    }
}
