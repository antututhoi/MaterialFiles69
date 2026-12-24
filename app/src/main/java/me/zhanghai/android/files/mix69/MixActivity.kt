package me.zhanghai.android.files.mix69

import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity

/** Base of the other pages in this style: content, and a bar with a back arrow (at the bottom or top like the file screen). */
abstract class MixActivity : AppActivity() {
    protected lateinit var content: FrameLayout
    protected lateinit var bar: LinearLayout
    protected lateinit var titleView: TextView
    protected lateinit var line2: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MixToast.attach(this)
        frame()
    }

    override fun onResume() {
        super.onResume()
        MixToast.attach(this)
    }

    protected fun frame() {
        val low = MixPrefs.bottomBar
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(mc(C.BG))
        }
        val top = View(this).apply { setBackgroundColor(mc(if (low) C.BG else C.TITLE_BAR)) }
        val bottom = View(this).apply { setBackgroundColor(mc(if (low) C.TITLE_BAR else C.BG)) }
        content = FrameLayout(this)
        titleView = mixText("", 14.5f, mc(C.TITLE_TEXT), true).apply { ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }
        line2 = mixText("", 11f, mc(C.TITLE_DIM)).apply { visibility = View.GONE }
        bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(mc(C.TITLE_BAR))
            addView(barButton(R.drawable.mix_ic_arrow_back, "Back", mc(C.TITLE_ICON), 22f) { onBackPressedDispatcher.onBackPressed() }, lp(dp(56), MATCH))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(titleView)
                addView(line2)
            }, lp(0, MATCH, 1f))
        }
        root.addView(top, lp(MATCH, 0))
        if (!low) root.addView(bar, lp(MATCH, dp(49)))
        root.addView(content, lp(MATCH, 0, 1f))
        if (low) root.addView(bar, lp(MATCH, dp(49)))
        root.addView(bottom, lp(MATCH, 0))
        setContentView(root)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT < 35) @Suppress("DEPRECATION") {
            window.statusBarColor = 0
            window.navigationBarColor = 0
        }
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = if (low) MixSkin.current.isLight else MixSkin.current.titleIsLight
            isAppearanceLightNavigationBars = if (low) MixSkin.current.titleIsLight else MixSkin.current.isLight
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = i.getInsets(WindowInsetsCompat.Type.ime()).bottom
            fun h(x: View, n: Int) {
                x.layoutParams = x.layoutParams.apply { height = n }
            }
            h(top, b.top)
            h(bottom, maxOf(b.bottom, ime))
            v.setPadding(b.left, 0, b.right, 0)
            i
        }
        ViewCompat.requestApplyInsets(root)
    }

    protected fun title(t: CharSequence, second: CharSequence? = null) {
        titleView.text = t
        line2.text = second
        line2.visibility = if (second.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    protected fun button(icon: Int, name: String, onClick: (View) -> Unit): View =
        barButton(icon, name, mc(C.TITLE_ICON), 22f) { onClick(it) }.also { bar.addView(it, lp(dp(48), ViewGroup.LayoutParams.MATCH_PARENT)) }
}
