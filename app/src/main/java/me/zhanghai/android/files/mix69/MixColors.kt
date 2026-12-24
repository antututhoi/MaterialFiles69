package me.zhanghai.android.files.mix69

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import me.zhanghai.android.files.R

/** Colour window and the skin windows. */
object MixColors {
    fun pick(c: Context, title: String, start: Int, onPick: (Int) -> Unit) {
        val hsv = FloatArray(3).also { Color.colorToHSV(start, it) }
        var color = start or 0xFF000000.toInt()
        MixDialog(c, title).apply {
            val sample = View(c)
            add(sample, c.dp(46), 2f)
            val hex = MixField(c, "Colour code", "")
            val bars = ArrayList<SeekBar>()
            var busy = false
            fun show(from: Int) {
                busy = true
                sample.background = GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = c.dp(8).toFloat()
                    setStroke(1, mc(C.DIM))
                }
                if (from != 1) hex.value = "%06X".format(color and 0xFFFFFF)
                if (from != 2) {
                    bars[0].progress = hsv[0].toInt()
                    bars[1].progress = (hsv[1] * 100).toInt()
                    bars[2].progress = (hsv[2] * 100).toInt()
                }
                busy = false
            }
            for ((i, n) in listOf("Colour" to 360, "Strength" to 100, "Brightness" to 100).withIndex()) {
                add(LinearLayout(c).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(c.mixText(n.first, 12f, mc(C.POPUP_TEXT), true), lp(c.dp(80), WRAP))
                    addView(SeekBar(c).apply {
                        max = n.second
                        progressTintList = android.content.res.ColorStateList.valueOf(mc(C.ACCENT))
                        thumbTintList = android.content.res.ColorStateList.valueOf(mc(C.ACCENT))
                        bars += this
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(b: SeekBar, p: Int, user: Boolean) {
                                if (!user || busy) return
                                if (i == 0) hsv[0] = p.toFloat().coerceAtMost(359f) else hsv[i] = p / 100f
                                color = Color.HSVToColor(hsv)
                                show(2)
                            }

                            override fun onStartTrackingTouch(b: SeekBar) = Unit
                            override fun onStopTrackingTouch(b: SeekBar) = Unit
                        })
                    }, lp(0, WRAP, 1f))
                }, c.dp(42))
            }
            add(hex, top = 6f)
            hex.edit.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, x: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (busy) return
                    val t = s.toString().trim().trimStart('#')
                    if (t.length != 6) return
                    color = runCatching { Color.parseColor("#$t") }.getOrNull() ?: return
                    Color.colorToHSV(color, hsv)
                    show(1)
                }
            })
            show(0)
            button("Cancel")
            button("OK") { onPick(color) }
            show()
        }
    }

    private fun swatch(c: Context, k: MixSkin): View = LinearLayout(c).apply {
        for (x in listOf(C.BG, C.TITLE_BAR, C.ACCENT, C.FOLDER, C.TEXT)) addView(View(c).apply {
            background = GradientDrawable().apply {
                setColor(k[x])
                setStroke(1, 0x66888888)
            }
        }, lp(c.dp(15), c.dp(26)))
    }

    /** Settings > SKINS */
    fun skins(c: Context, changed: () -> Unit) {
        MixDialog(c, "Skins").apply {
            fun line(k: MixSkin) = add(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = c.dp(42)
                background = pressBg()
                addView(c.iconView(if (k.name == MixSkin.current.name) R.drawable.mix_ic_radio_button_checked else R.drawable.mix_ic_radio_button_unchecked, mc(C.ACCENT), 20f, 34f))
                addView(c.mixText(k.name, 13.5f, mc(C.POPUP_TEXT), true), lp(0, WRAP, 1f).apply { marginStart = c.dp(6) })
                addView(swatch(c, k))
                setOnClickListener {
                    dismiss()
                    MixSkin.use(k)
                    MixLook.sync()
                    changed()
                }
                if (k.custom) setOnLongClickListener {
                    c.ask("Remove", "Remove the skin \"${k.name}\"?", "Remove") {
                        MixSkin.remove(k.name)
                        dismiss()
                        skins(c, changed)
                    }
                    true
                }
            })
            MixSkin.saved().forEach { line(it) }
            MixSkin.presets.forEach { line(it) }
            button("Edit") { edit(c, MixSkin.current, changed) }
            button("Own colour") {
                pick(c, "Main colour", mc(C.ACCENT)) { col ->
                    val base = MixSkin.current
                    val k = if (base.isLight) MixSkin.light("My light skin", col) else if (base[C.BG] == Color.BLACK) MixSkin.amoled("My black skin", col) else MixSkin.dark("My dark skin", col)
                    val own = k.renamed(k.name)
                    MixSkin.save(own)
                    MixSkin.use(own)
                    MixLook.sync()
                    changed()
                }
            }
            show()
        }
    }

    /** Every colour of the skin by itself. */
    fun edit(c: Context, start: MixSkin, changed: () -> Unit) {
        var k = if (start.custom) start else start.renamed(start.name + " (mine)")
        MixDialog(c, "Edit skin", wide = true).apply {
            val name = MixField(c, "Name", k.name)
            add(name, top = 2f)
            for (x in C.entries) {
                val s = View(c)
                fun paint() {
                    s.background = GradientDrawable().apply {
                        setColor(k[x])
                        cornerRadius = c.dp(5).toFloat()
                        setStroke(1, 0x88888888.toInt())
                    }
                }
                paint()
                add(LinearLayout(c).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = c.dp(38)
                    background = pressBg()
                    addView(c.mixText(x.label, 13.5f, mc(C.POPUP_TEXT), true), lp(0, WRAP, 1f))
                    addView(s, lp(c.dp(44), c.dp(24)))
                    setOnClickListener {
                        pick(c, x.label, k[x]) {
                            k = k.with(x, it)
                            paint()
                        }
                    }
                })
            }
            check("Icons on coloured squares", k.tiles) { k = k.withTiles(it) }
            button("Cancel")
            button("Save") {
                val own = k.renamed(name.value.trim().ifEmpty { "My skin" })
                MixSkin.save(own)
                MixSkin.use(own)
                MixLook.sync()
                changed()
            }
            show()
        }
    }
}

/** Keeps the other screens of the app (text editor, pictures, normal settings) near the skin. */
object MixLook {
    fun sync() {
        val k = MixSkin.current
        val hsv = FloatArray(3).also { Color.colorToHSV(k[C.ACCENT], it) }
        val near = if (hsv[1] < .15f) "white" else when (hsv[0]) {
            in 0f..14f, in 345f..360f -> "red"
            in 14f..45f -> "orange"
            in 45f..75f -> "yellow"
            in 75f..160f -> "green"
            in 160f..200f -> "cyan"
            in 200f..255f -> "blue"
            in 255f..300f -> "purple"
            else -> "pink"
        }
        MixPrefs.sp.edit().putString("mod69_accent", near).putBoolean("mod69_amoled", k[C.BG] == Color.BLACK).apply()
        me.zhanghai.android.files.settings.Settings.NIGHT_MODE.putValue(
            if (k.isLight) me.zhanghai.android.files.theme.night.NightMode.OFF else me.zhanghai.android.files.theme.night.NightMode.ON,
        )
    }
}
