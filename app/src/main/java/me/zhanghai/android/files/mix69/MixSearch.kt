package me.zhanghai.android.files.mix69

import android.app.DatePickerDialog
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import me.zhanghai.android.files.R

/** "Search recursively": the word, how to compare it, and all the limits. */
object MixSearch {
    private val types = listOf(
        "all" to "All", "folder" to "Folder", "file" to "File", MixCategory.IMAGE to "Image", MixCategory.AUDIO to "Audio", MixCategory.VIDEO to "Video",
        MixCategory.DOCUMENT to "Document", MixCategory.ARCHIVE to "Archive", MixCategory.APK to "APK",
    )
    private val units = listOf("B", "KiB", "MiB", "GiB")

    fun show(s: MixFragment, word: String) {
        val c = s.ctx
        val old = s.tab.query?.let { MixQuery.parse(it) }
        MixDialog(c, "Search recursively").apply {
            val mode = MixDropDown(c, MixMatch.modes, old?.mode ?: MixPrefs.filterMode.coerceIn(0, 4))
            val text = MixField(c, "", word.ifEmpty { old?.text.orEmpty() }, hint = "Type the word")
            add(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(mode)
                addView(text, lp(0, WRAP, 1f).apply { marginStart = c.dp(8) })
            }, top = 2f)
            // ---- options, foldable
            val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
            val arrow = c.iconView(R.drawable.mix_ic_expand_more, mc(C.ACCENT), 20f)
            var open = MixPrefs.str("search_open", "0") == "1" || old != null
            fun fold() {
                box.visibility = if (open) View.VISIBLE else View.GONE
                arrow.rotation = if (open) 0f else -90f
            }
            add(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = c.dp(36)
                background = pressBg()
                addView(arrow)
                addView(c.mixText("Options", 13.5f, mc(C.POPUP_TEXT), true), lp(WRAP, WRAP).apply { marginStart = c.dp(4) })
                setOnClickListener {
                    open = !open
                    MixPrefs.putStr("search_open", if (open) "1" else "0")
                    fold()
                }
            }, top = 4f)
            add(box)
            val type = MixDropDown(c, types.map { it.second }, types.indexOfFirst { it.first == old?.type }.coerceAtLeast(0))
            box.addView(LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(c.mixText("Type:", 13.5f, mc(C.POPUP_TEXT), true))
                addView(type, lp(WRAP, WRAP).apply { marginStart = c.dp(6) })
            })
            fun tick(t: String, on: Boolean) = MixCheckRow(c, t, on, null, true) { }.also {
                it.minimumHeight = c.dp(30)
                box.addView(it, lp(MATCH, WRAP))
            }
            val current = tick("Current folder", old?.currentOnly ?: false)
            val content = tick("File content", old?.content ?: false)
            val inside = tick("Inside Archive", old?.insideArchive ?: false)
            val noSearch = tick("Ignore .nosearch files", old?.ignoreNoSearch ?: false)
            val hidden = tick("Hidden files", old?.hidden ?: s.showHidden)
            fun size(label: String, bytes: Long): () -> Long {
                var u = 0
                var v = bytes
                while (v >= 1024 && v % 1024 == 0L && u < 3) {
                    v /= 1024
                    u++
                }
                val unit = MixDropDown(c, units, if (bytes == 0L) 2 else u)
                val e = EditText(c).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    setText(if (bytes == 0L) "" else v.toString())
                    hint = "0"
                    textSize = 13.5f
                    setTextColor(mc(C.PATH_TEXT))
                    setHintTextColor(mc(C.DIM))
                    backgroundTintList = android.content.res.ColorStateList.valueOf(mc(C.ACCENT))
                    gravity = Gravity.CENTER
                }
                box.addView(LinearLayout(c).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(c.mixText(label, 13.5f, mc(C.POPUP_TEXT), true))
                    addView(e, lp(c.dp(70), WRAP).apply { marginStart = c.dp(8) })
                    addView(unit, lp(WRAP, WRAP).apply { marginStart = c.dp(8) })
                })
                return { ((e.text.toString().toDoubleOrNull() ?: 0.0) * (1L shl (10 * unit.selected))).toLong() }
            }
            val larger = size("Larger than:", old?.larger ?: 0)
            val smaller = size("Smaller than:", old?.smaller ?: 0)
            fun date(label: String, ms: Long): () -> Long {
                var v = ms
                lateinit var t: TextView
                fun show() {
                    t.text = "$label ${if (v == 0L) "Not Specified" else MixFormat.dateLong(v)}"
                }
                t = c.mixText("", 13.5f, mc(C.POPUP_TEXT), true).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = pressBg()
                    setOnClickListener {
                        val k = Calendar.getInstance().apply { if (v != 0L) timeInMillis = v }
                        DatePickerDialog(c, { _, y, m, d ->
                            v = Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis
                            show()
                        }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show()
                    }
                    setOnLongClickListener {
                        v = 0
                        show()
                        true
                    }
                }
                box.addView(t, lp(MATCH, c.dp(36)))
                show()
                return { v }
            }
            val before = date("Date before:", old?.before ?: 0)
            val after = date("Date after:", old?.after ?: 0)
            fold()
            fun go() {
                val q = MixQuery(
                    text.value.trim(), mode.selected, types[type.selected].first, current.checked, content.checked, inside.checked, noSearch.checked,
                    hidden.checked, larger(), smaller(), before(), after(),
                )
                if (q.text.isEmpty() && q.type == "all" && q.larger == 0L && q.smaller == 0L && q.before == 0L && q.after == 0L) {
                    c.say("Type a word or choose something to look for")
                    return
                }
                if (q.mode == 4 && runCatching { Regex(q.text) }.isFailure) {
                    c.say("This pattern has a mistake")
                    return
                }
                dismiss()
                s.bars.closeSearch()
                s.search(q)
            }
            text.edit.imeOptions = EditorInfo.IME_ACTION_SEARCH
            text.edit.setOnEditorActionListener { _, _, _ -> go(); true }
            button("Go", keep = true) { go() }
            show()
            text.focus(text.value.length)
        }
    }
}
