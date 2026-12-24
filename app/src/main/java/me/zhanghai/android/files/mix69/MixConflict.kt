package me.zhanghai.android.files.mix69

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import coil.load
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filejob.FileJobConflictAction
import me.zhanghai.android.files.filelist.name
import me.zhanghai.android.files.filelist.supportsThumbnail
import me.zhanghai.android.files.filelist.toUserFriendlyString

/** "File Exists": what to do when there is already something with this name. */
object MixConflict {
    const val KEEP_BOTH = "\u0000both"

    fun dialog(c: Context, source: FileItem, target: FileItem, merge: Boolean, answer: (FileJobConflictAction, String?, Boolean) -> Unit): Dialog {
        val d = MixDialog(c, if (merge) "Folder Exists" else "File Exists", cross = false)
        fun file(label: String, f: FileItem): View = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(c).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(MixIcons.of(c, f))
                if (f.supportsThumbnail) load(f.path to f.attributes) { size(128, 128) }
            }, lp(c.dp(40), c.dp(40)))
            addView(LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                addView(c.mixText(label, 11f, mc(C.ACCENT), true))
                addView(c.mixText(f.name, 13f, mc(C.POPUP_TEXT), true, 2))
                addView(c.mixText(f.path.parent?.toUserFriendlyString().orEmpty(), 10.5f, mc(C.DIM), false, 2))
                val time = MixFormat.dateLong(f.attributes.lastModifiedTime().toMillis())
                addView(c.mixText(if (f.attributes.isDirectory) time else "${MixFormat.size(f.attributes.size())}  |  $time", 11f, mc(C.DIM)))
            }, lp(0, WRAP, 1f).apply { marginStart = c.dp(12) })
        }
        d.add(file("There already", target), top = 2f)
        d.add(file("New", source), top = 8f)
        var all = false
        fun choice(t: String, sub: String, f: () -> Unit) = d.row(t, sub) { f() }
        if (merge) choice("Merge", "Both contents go into one folder.") { answer(FileJobConflictAction.MERGE_OR_REPLACE, null, all) }
        else choice("Replace", "The new file takes the place of the old one.") { answer(FileJobConflictAction.MERGE_OR_REPLACE, null, all) }
        choice("Skip", "Leave this one out.") { answer(FileJobConflictAction.SKIP, null, all) }
        choice("Keep both", "The new one gets a number behind its name.") { answer(FileJobConflictAction.RENAME, KEEP_BOTH, all) }
        choice("New name", "Type another name.") {
            c.askText("New name", "Enter The Name", target.name, "OK") { n ->
                val t = n.trim()
                if (t.isEmpty() || t.contains('/') || t == target.name) c.say("This name can't be used") else answer(FileJobConflictAction.RENAME, t, false)
            }
        }
        d.check("Remember", false, "Do the same with all others", left = true) { all = it }
        d.button("Abort", keep = true) { answer(FileJobConflictAction.CANCEL, null, false) }
        d.dialog.setCanceledOnTouchOutside(false)
        return d.dialog
    }
}
