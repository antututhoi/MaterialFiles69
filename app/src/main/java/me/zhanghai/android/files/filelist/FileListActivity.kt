/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContract
import androidx.fragment.app.commit
import java8.nio.file.Path
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.mix69.MixFragment
import me.zhanghai.android.files.mix69.MixPrefs
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.extraPath
import me.zhanghai.android.files.util.putArgs

class FileListActivity : AppActivity() {
    // 69 mod: the MiXplorer-style screen or the normal one
    private var fragment: FileListFragment? = null
    private var mix: MixFragment? = null

    private fun showFiles() {
        val on = MixPrefs.on
        mix = if (on) MixFragment.create(intent) else null
        fragment = if (on) null else FileListFragment().putArgs(FileListFragment.Args(intent))
        supportFragmentManager.commit { replace(android.R.id.content, (mix ?: fragment)!!) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        // 69 mod: "Startup lock" - ask for the phone's PIN / pattern / fingerprint before showing files
        me.zhanghai.android.files.mod69.Mod69Lock.guard(this)
        // 69 mod: show the error of a crash last time (to send it)
        me.zhanghai.android.files.mod69.Mod69CrashLog.showIfAny(this)
        if (savedInstanceState == null) {
            showFiles()
        } else {
            val old = supportFragmentManager.findFragmentById(android.R.id.content)
            fragment = old as? FileListFragment
            mix = old as? MixFragment
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        mix?.handle(intent)
    }

    // 69 mod: startup lock - show the files again once unlocked
    override fun onResume() {
        super.onResume()
        // the look was switched in the settings
        if (MixPrefs.on != (mix != null)) showFiles()
        if (!me.zhanghai.android.files.mod69.Mod69Look.startupLock ||
            me.zhanghai.android.files.mod69.Mod69Lock.isUnlocked
        ) {
            findViewById<View>(android.R.id.content)?.visibility = View.VISIBLE
        }
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (fragment?.onKeyShortcut(keyCode, event) == true || mix?.onKey(keyCode, event) == true) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    companion object {
        fun createViewIntent(path: Path): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_VIEW)
                .apply { extraPath = path }
    }

    class OpenFileContract : ActivityResultContract<List<MimeType>, Path?>() {
        override fun createIntent(context: Context, input: List<MimeType>): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT)
                .setType(MimeType.ANY.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, input.map { it.value }.toTypedArray())

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class CreateFileContract : ActivityResultContract<Triple<MimeType, String?, Path?>, Path?>() {
        override fun createIntent(
            context: Context,
            input: Triple<MimeType, String?, Path?>
        ): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_CREATE_DOCUMENT)
                .setType(input.first.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .apply {
                    input.second?.let { putExtra(Intent.EXTRA_TITLE, it) }
                    input.third?.let { extraPath = it }
                }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class OpenDirectoryContract : ActivityResultContract<Path?, Path?>() {
        override fun createIntent(context: Context, input: Path?): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .apply { input?.let { extraPath = it } }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }
}
