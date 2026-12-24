package me.zhanghai.android.files.mix69

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.lang.ref.WeakReference
import me.zhanghai.android.files.R

internal const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

internal fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + .5f).toInt()
internal fun Context.dp(v: Int): Int = dp(v.toFloat())
internal fun View.dp(v: Float): Int = context.dp(v)
internal fun View.dp(v: Int): Int = context.dp(v.toFloat())

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

/** A line of text in the size / colour of the skin. */
internal fun Context.mixText(
    text: CharSequence?, size: Float, color: Int, bold: Boolean = false, lines: Int = 1,
): TextView = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size * MixPrefs.textScale / 100f)
    setTextColor(color)
    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    if (lines > 0) maxLines = lines
    if (lines == 1) isSingleLine = true
    ellipsize = TextUtils.TruncateAt.END
    this.text = text
}

internal fun Context.mixIcon(@DrawableRes id: Int, color: Int): Drawable =
    AppCompatResources.getDrawable(this, id)!!.mutate().apply { setTint(color) }

/** Flat highlight while a finger is down, like MiXplorer (no ripple). */
internal fun pressBg(pressed: Int = mc(C.PRESSED), normal: Drawable? = null): Drawable = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(pressed))
    addState(intArrayOf(android.R.attr.state_focused), ColorDrawable(pressed))
    addState(intArrayOf(), normal ?: ColorDrawable(Color.TRANSPARENT))
    setExitFadeDuration(120)
}

internal fun Context.iconView(@DrawableRes id: Int, color: Int, size: Float, box: Float = size): ImageView = ImageView(this).apply {
    setImageDrawable(mixIcon(id, color))
    scaleType = ImageView.ScaleType.FIT_CENTER
    val pad = dp((box - size) / 2)
    setPadding(pad, pad, pad, pad)
    layoutParams = lp(dp(box), dp(box))
}

// ------------------------------------------------------------------ short green messages

/** The rounded message at the bottom of the screen. */
object MixToast {
    private val main = Handler(Looper.getMainLooper())
    private var host = WeakReference<Activity>(null)
    private var view: TextView? = null
    private val hide = Runnable { remove() }

    fun attach(activity: Activity) {
        host = WeakReference(activity)
    }

    fun show(context: Context, text: CharSequence, force: Boolean = false, long: Boolean = false) {
        if (!force && !MixPrefs.showToast) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { show(context, text, force, long) }
            return
        }
        val activity = context.findActivity() ?: host.get()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            android.widget.Toast.makeText(context.applicationContext, text, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        remove()
        val decor = activity.window.decorView as? ViewGroup ?: return
        val v = activity.mixText(text, 13f, mc(C.TOAST_TEXT), true, 6).apply {
            gravity = Gravity.CENTER
            val h = dp(17)
            setPadding(h, dp(10), h, dp(10))
            background = GradientDrawable().apply {
                setColor(mc(C.TOAST))
                cornerRadius = dp(18).toFloat()
            }
            elevation = dp(8).toFloat()
        }
        val insets = ViewCompat.getRootWindowInsets(decor)
        val bottom = insets?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())?.bottom ?: 0
        decor.addView(
            v,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = bottom + v.dp(104)
                leftMargin = v.dp(24)
                rightMargin = v.dp(24)
            },
        )
        view = v
        main.postDelayed(hide, if (long) 4000L else 1900L)
    }

    private fun remove() {
        main.removeCallbacks(hide)
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
    }
}

internal fun Context.say(text: CharSequence) = MixToast.show(this, text)

// ------------------------------------------------------------------ pop-up menus

/** One row of a menu. */
class MixItem(
    val title: CharSequence,
    @DrawableRes val icon: Int = 0,
    /** tick box: null = none */
    val checked: Boolean? = null,
    /** round choice button: null = none */
    val radio: Boolean? = null,
    val subtitle: CharSequence? = null,
    val center: Boolean = false,
    val enabled: Boolean = true,
    @DrawableRes val sideIcon: Int = 0,
    val onSide: (() -> Unit)? = null,
    val onLong: (() -> Unit)? = null,
    val onClick: () -> Unit = {},
)

/** MiXplorer-style menu: plain rows on the skin's background, next to the button that opened it. */
object MixPopup {
    private var open: PopupWindow? = null

    fun close() {
        runCatching { open?.dismiss() }
        open = null
    }

    /**
     * @param anchor the button; the menu opens above it when it sits in the lower half of the screen
     * @param header an extra view on top (or null)
     */
    fun show(anchor: View, items: List<MixItem>, header: View? = null, alignEnd: Boolean? = null): PopupWindow? {
        close()
        if (items.isEmpty() && header == null) return null
        val context = anchor.context
        val hasIcons = items.any { it.icon != 0 || it.checked != null || it.radio != null }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        lateinit var window: PopupWindow
        header?.let { list.addView(it) }
        for (item in items) list.addView(row(context, item, hasIcons) { window.dismiss() })
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
            background = GradientDrawable().apply {
                setColor(mc(C.POPUP))
                if (MixSkin.current.isLight) setStroke(1, mc(C.LINE))
            }
        }
        val screen = Rect().also { anchor.getWindowVisibleDisplayFrame(it) }
        val at = IntArray(2).also { anchor.getLocationOnScreen(it) }
        val maxW = screen.width() - anchor.dp(24)
        list.measure(
            View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val wide = if (items.any { it.sideIcon != 0 }) {
            // the stretching space in front of the side button takes all room it gets, so add up what is really needed
            (0 until list.childCount).maxOf { i ->
                val r = list.getChildAt(i)
                r.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                r.measuredWidth
            }
        } else list.measuredWidth
        val w = wide.coerceIn(anchor.dp(124), maxW)
        val above = at[1] + anchor.height / 2 > screen.top + screen.height() / 2
        val room = if (above) at[1] - screen.top - anchor.dp(8) else screen.bottom - (at[1] + anchor.height) - anchor.dp(8)
        // a long menu next to a low button may cover the bars, so it keeps as many rows visible as possible
        val h = list.measuredHeight.coerceAtMost(if (above) room.coerceAtLeast(anchor.dp(160)) else room.coerceAtLeast(anchor.dp(160)))
        val end = alignEnd ?: (at[0] + anchor.width / 2 > screen.left + screen.width() / 2)
        val x = (if (end) at[0] + anchor.width - w else at[0]).coerceIn(screen.left + anchor.dp(6), (screen.right - w - anchor.dp(6)).coerceAtLeast(screen.left))
        val y = (if (above) at[1] - h else at[1] + anchor.height).coerceAtLeast(screen.top)
        window = PopupWindow(scroll, w, h, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = anchor.dp(if (MixSkin.current.isLight) 8 else 0).toFloat()
            animationStyle = 0
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            setOnDismissListener { if (open === this) open = null }
        }
        if (anchor.windowToken == null) return null
        window.showAtLocation(anchor.rootView, Gravity.TOP or Gravity.START, x, y)
        open = window
        return window
    }

    private fun row(context: Context, item: MixItem, hasIcons: Boolean, dismiss: () -> Unit): View = with(context) {
        LinearLayout(this).apply {
            gravity = if (item.center) Gravity.CENTER else Gravity.CENTER_VERTICAL
            minimumHeight = dp(38)
            setPadding(dp(17), dp(4), dp(17), dp(4))
            background = pressBg()
            isEnabled = item.enabled
            alpha = if (item.enabled) 1f else .4f
            val box = when {
                item.checked != null -> if (item.checked) R.drawable.mix_ic_check_box else R.drawable.mix_ic_check_box_outline_blank
                item.radio != null -> if (item.radio) R.drawable.mix_ic_radio_button_checked else R.drawable.mix_ic_radio_button_unchecked
                else -> item.icon
            }
            if (box != 0) {
                addView(iconView(box, mc(C.ACCENT), 19f).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(13) })
            } else if (hasIcons && !item.center) {
                addView(View(context), lp(dp(32), 1))
            }
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(mixText(item.title, 13.5f, mc(C.POPUP_TEXT), true, 2).apply { if (item.center) gravity = Gravity.CENTER })
                    item.subtitle?.let { addView(mixText(it, 11f, mc(C.DIM), false, 6)) }
                },
                lp(if (item.center) WRAP else 0, WRAP, if (item.center) 0f else 1f).apply { if (!item.center) width = WRAP },
            )
            if (item.sideIcon != 0) {
                addView(View(context), lp(0, 1, 1f))
                addView(iconView(item.sideIcon, mc(C.ACCENT), 19f, 34f).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginStart = dp(16)
                    background = pressBg()
                    setOnClickListener {
                        dismiss()
                        item.onSide?.invoke()
                    }
                })
            }
            if (item.enabled) {
                setOnClickListener {
                    dismiss()
                    item.onClick()
                }
                item.onLong?.let { l ->
                    setOnLongClickListener {
                        dismiss()
                        l()
                        true
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ windows

/** MiXplorer-style window: title with a cross, the content, and square buttons at the right. */
class MixDialog(val context: Context, title: CharSequence?, icon: Drawable? = null, cross: Boolean = true, wide: Boolean = false) {
    val dialog = Dialog(context, R.style.Mix_Dialog)
    val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val buttons = LinearLayout(context).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        visibility = View.GONE
        setPadding(0, dp(12), 0, 0)
    }
    val titleView: TextView
    val crossView: ImageView
    private val root: LinearLayout
    val scroll: ScrollView

    init {
        titleView = context.mixText(title, 15f, mc(C.POPUP_TEXT), true, 3)
        crossView = context.iconView(R.drawable.mix_ic_close, mc(C.ACCENT), 20f, 40f).apply {
            background = pressBg()
            contentDescription = "Close"
            visibility = if (cross) View.VISIBLE else View.GONE
            setOnClickListener { dialog.cancel() }
        }
        scroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(14), dp(16))
            background = GradientDrawable().apply {
                setColor(mc(C.POPUP))
                if (MixSkin.current.isLight) setStroke(1, mc(C.LINE))
            }
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(42)
                    icon?.let { ic ->
                        addView(
                            ImageView(context).apply {
                                setImageDrawable(ic)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            },
                            lp(dp(34), dp(34)).apply { marginEnd = dp(12) },
                        )
                    }
                    addView(titleView, lp(0, WRAP, 1f))
                    addView(crossView)
                },
                lp(MATCH, WRAP),
            )
            addView(scroll, lp(MATCH, 0, 1f))
            addView(buttons, lp(MATCH, WRAP))
        }
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val screen = context.resources.displayMetrics.widthPixels
            val max = context.dp(if (wide) 560 else 420)
            setLayout((screen - context.dp(if (wide) 28 else 56)).coerceAtMost(max), WRAP)
            setDimAmount(.72f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setWindowAnimations(0)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    fun add(v: View, height: Int = WRAP, top: Float = 0f): MixDialog {
        body.addView(v, lp(MATCH, height).apply { topMargin = context.dp(top) })
        return this
    }

    fun text(t: CharSequence, color: Int = mc(C.POPUP_TEXT), size: Float = 13.5f, bold: Boolean = false, top: Float = 6f): TextView {
        val v = context.mixText(t, size, color, bold, 0).apply { ellipsize = null }
        add(v, top = top)
        return v
    }

    /** [keep] = the window stays open after the tap (the action closes it itself). */
    fun button(title: CharSequence, keep: Boolean = false, onClick: () -> Unit = {}): TextView {
        val v = context.mixButton(title) {
            if (!keep) dialog.dismiss()
            onClick()
        }
        buttons.visibility = View.VISIBLE
        buttons.addView(v, lp(WRAP, context.dp(40)).apply { marginStart = context.dp(18); marginEnd = context.dp(4) })
        return v
    }

    /** A plain row (or a row with a tick box at the right, as in MiXplorer's option windows). */
    fun row(title: CharSequence, subtitle: CharSequence? = null, @DrawableRes icon: Int = 0, onLong: (() -> Unit)? = null, onClick: () -> Unit): View {
        val v = with(context) {
            LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(38)
                setPadding(0, dp(5), dp(4), dp(5))
                background = pressBg()
                if (icon != 0) addView(iconView(icon, mc(C.ACCENT), 21f).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(14) })
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(mixText(title, 13.5f, mc(C.POPUP_TEXT), true, 3))
                        subtitle?.let { addView(mixText(it, 11f, mc(C.DIM), false, 6)) }
                    },
                    lp(0, WRAP, 1f),
                )
                setOnClickListener { onClick() }
                onLong?.let { l -> setOnLongClickListener { l(); true } }
            }
        }
        add(v)
        return v
    }

    fun check(title: CharSequence, checked: Boolean, subtitle: CharSequence? = null, left: Boolean = false, onChange: (Boolean) -> Unit): MixCheckRow {
        val v = MixCheckRow(context, title, checked, subtitle, left, onChange)
        add(v)
        return v
    }

    fun onCancel(f: () -> Unit): MixDialog {
        dialog.setOnCancelListener { f() }
        return this
    }

    fun show(): MixDialog {
        val a = context.findActivity()
        if (a != null && (a.isFinishing || a.isDestroyed)) return this
        dialog.show()
        return this
    }

    fun dismiss() = runCatching { dialog.dismiss() }.let { }
}

internal fun Context.mixButton(title: CharSequence, onClick: () -> Unit): TextView =
    mixText(title.toString().uppercase(), 13f, mc(C.BUTTON_TEXT), true).apply {
        gravity = Gravity.CENTER
        minWidth = dp(42)
        setPadding(dp(14), 0, dp(14), 0)
        background = pressBg(MixSkin.mix(mc(C.ACCENT), mc(C.BUTTON), .45f), ColorDrawable(mc(C.BUTTON)))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

/** Title (+ explanation) with a square tick box. */
class MixCheckRow(
    context: Context, title: CharSequence, checked: Boolean, subtitle: CharSequence?, left: Boolean, private val onChange: (Boolean) -> Unit,
) : LinearLayout(context) {
    private val box = context.iconView(R.drawable.mix_ic_check_box, mc(C.ACCENT), 21f)
    var checked = checked
        set(v) {
            field = v
            update()
        }

    init {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(38)
        setPadding(0, dp(5), dp(2), dp(5))
        background = pressBg()
        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(context.mixText(title, 13.5f, mc(C.POPUP_TEXT), true, 3))
            subtitle?.let { addView(context.mixText(it, 11f, mc(C.DIM), false, 6)) }
        }
        if (left) {
            addView(box)
            addView(texts, lp(0, WRAP, 1f).apply { marginStart = dp(10) })
        } else {
            addView(texts, lp(0, WRAP, 1f))
            addView(box, lp(dp(21), dp(21)).apply { marginStart = dp(14) })
        }
        setOnClickListener {
            this.checked = !this.checked
            onChange(this.checked)
        }
        update()
    }

    private fun update() {
        box.setImageDrawable(context.mixIcon(if (checked) R.drawable.mix_ic_check_box else R.drawable.mix_ic_check_box_outline_blank, mc(C.ACCENT)))
        contentDescription = null
        isSelected = checked
    }
}

/** A round choice list inside a window. */
class MixRadioGroup(context: Context, private val options: List<CharSequence>, selected: Int, private val onPick: (Int) -> Unit = {}) : LinearLayout(context) {
    var selected = selected
        private set
    private val dots = ArrayList<ImageView>()

    init {
        orientation = VERTICAL
        options.forEachIndexed { i, t ->
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(30)
                setPadding(dp(4), dp(2), 0, dp(2))
                background = pressBg()
                val dot = context.iconView(R.drawable.mix_ic_radio_button_unchecked, mc(C.ACCENT), 21f)
                dots.add(dot)
                addView(dot)
                addView(context.mixText(t, 13.5f, mc(C.POPUP_TEXT), true, 2), lp(0, WRAP, 1f).apply { marginStart = dp(8) })
                setOnClickListener { pick(i) }
            })
        }
        update()
    }

    fun pick(i: Int) {
        selected = i
        update()
        onPick(i)
    }

    private fun update() = dots.forEachIndexed { i, d ->
        d.setImageDrawable(context.mixIcon(if (i == selected) R.drawable.mix_ic_radio_button_checked else R.drawable.mix_ic_radio_button_unchecked, mc(C.ACCENT)))
    }
}

/** Text box with a small label above and a coloured line below. */
class MixField(context: Context, label: CharSequence, value: String = "", number: Boolean = false, multi: Boolean = false, hint: CharSequence? = null) : LinearLayout(context) {
    val edit: EditText
    var value: String
        get() = edit.text.toString()
        set(v) {
            edit.setText(v)
            edit.setSelection(v.length)
        }

    init {
        orientation = VERTICAL
        if (label.isNotEmpty()) addView(context.mixText(label, 10.5f, mc(C.PATH_TEXT), true))
        edit = EditText(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * MixPrefs.textScale / 100f)
            setTextColor(mc(C.PATH_TEXT))
            setHintTextColor(mc(C.DIM))
            this.hint = hint
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(7))
            backgroundTintList = ColorStateList.valueOf(mc(C.ACCENT))
            highlightColor = mc(C.ACCENT) and 0x00FFFFFF or 0x88000000.toInt()
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                setTextCursorDrawable(GradientDrawable().apply {
                    setColor(mc(C.ACCENT))
                    setSize(dp(2), 0)
                })
            }
            inputType = when {
                number -> InputType.TYPE_CLASS_NUMBER
                multi -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            if (!multi) isSingleLine = true
            setText(value)
        }
        addView(edit, lp(MATCH, WRAP))
    }

    fun focus(from: Int = 0, to: Int = edit.text.length) {
        edit.requestFocus()
        edit.setSelection(from.coerceIn(0, edit.text.length), to.coerceIn(0, edit.text.length))
        edit.postDelayed({
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(edit, 0)
        }, 150)
    }
}

/** Text with a little triangle; a tap shows the choices. */
class MixDropDown(context: Context, private val options: List<String>, selected: Int, size: Float = 13.5f, private val onPick: (Int) -> Unit = {}) : LinearLayout(context) {
    var selected = selected
        private set
    private val label = context.mixText("", size, mc(C.POPUP_TEXT), true)

    init {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(2), dp(6), 0, dp(6))
        background = pressBg()
        addView(label)
        addView(context.iconView(R.drawable.mix_ic_arrow_drop_down, mc(C.ACCENT), 22f))
        setOnClickListener {
            MixPopup.show(this, options.mapIndexed { i, t -> MixItem(t) { pick(i) } })
        }
        label.text = options.getOrElse(selected) { "" }
    }

    fun pick(i: Int) {
        selected = i
        label.text = options.getOrElse(i) { "" }
        onPick(i)
    }
}

/** Simple question: title, text, CANCEL + one more button. */
internal fun Context.ask(title: CharSequence, text: CharSequence, yes: CharSequence, onYes: () -> Unit) {
    MixDialog(this, title).apply {
        text(text)
        button("Cancel")
        button(yes) { onYes() }
        show()
    }
}

/** One text box in a window. */
internal fun Context.askText(
    title: CharSequence, label: CharSequence, value: String, ok: CharSequence = "OK", selectTo: Int = -1, number: Boolean = false, multi: Boolean = false,
    onOk: (String) -> Unit,
) {
    MixDialog(this, title).apply {
        val f = MixField(this@askText, label, value, number, multi)
        add(f, top = 8f)
        button("Cancel")
        button(ok) { onOk(f.value) }
        show()
        f.focus(0, if (selectTo >= 0) selectTo else value.length)
    }
}

/** Icon button of a bar: the name shows as a message while it is held. */
internal fun Context.barButton(@DrawableRes icon: Int, name: String, color: Int, size: Float = 21f, onLong: ((View) -> Unit)? = null, onClick: (View) -> Unit): ImageView =
    ImageView(this).apply {
        setImageDrawable(mixIcon(icon, color))
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = name
        val s = dp(size)
        // the icon is drawn at [size], the touch area is the whole cell
        addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ ->
            val w = r - l
            val h = b - t
            val px = ((w - s) / 2).coerceAtLeast(0)
            val py = ((h - s) / 2).coerceAtLeast(0)
            if (v.paddingLeft != px || v.paddingTop != py) v.post { v.setPadding(px, py, px, py) }
        }
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = pressBg(mc(C.TOOL_PRESSED))
        setOnClickListener { onClick(it) }
        setOnLongClickListener {
            if (onLong != null) onLong(it) else MixToast.show(this@barButton, name, force = true)
            true
        }
    }

/** Horizontal strip that never shows a scroll bar. */
internal fun Context.strip(content: View): HorizontalScrollView = HorizontalScrollView(this).apply {
    isHorizontalScrollBarEnabled = false
    overScrollMode = View.OVER_SCROLL_NEVER
    addView(content, FrameLayout.LayoutParams(WRAP, MATCH))
}

/** Swallows touches so that nothing behind a full overlay reacts. */
@Suppress("ClickableViewAccessibility")
internal fun View.solid(): View = apply { setOnTouchListener { _, _: MotionEvent -> true } }

internal fun View.fade(show: Boolean) {
    if (show == (visibility == View.VISIBLE)) return
    visibility = if (show) View.VISIBLE else View.GONE
    if (show && MixPrefs.animations) {
        alpha = 0f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 120
            addUpdateListener { alpha = it.animatedValue as Float }
            start()
        }
    } else {
        alpha = 1f
    }
}
