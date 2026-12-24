package me.zhanghai.android.files.mix69

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings

/** "Set as" for sounds. */
object MixSound {
    fun use(c: Context, file: String, type: Int) {
        if (!Settings.System.canWrite(c)) {
            c.say("Allow \"Modify system settings\", then try again")
            MixWindows.launch(c, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", c.packageName, null)))
            return
        }
        MixStat.load({
            val table = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            var uri: Uri? = null
            c.contentResolver.query(table, arrayOf(MediaStore.Audio.Media._ID), MediaStore.MediaColumns.DATA + "=?", arrayOf(file), null)?.use {
                if (it.moveToFirst()) uri = ContentUris.withAppendedId(table, it.getLong(0))
            }
            if (uri == null) uri = c.contentResolver.insert(table, ContentValues().apply { put(MediaStore.MediaColumns.DATA, file) })
            RingtoneManager.setActualDefaultRingtoneUri(c, type, uri!!)
        }) { c.say(if (it == null) "The phone didn't accept this sound" else "Done") }
    }
}
