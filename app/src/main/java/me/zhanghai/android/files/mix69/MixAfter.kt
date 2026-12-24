package me.zhanghai.android.files.mix69

import java8.nio.file.Path
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.mod69.Mod69Bin
import me.zhanghai.android.files.provider.linux.isLinuxPath

/** Things that wait for a job to end. */
object MixAfter {
    /** Moves [files] to the recycle bin once the archive [target] was written without a problem. */
    fun binWhenThere(target: Path, files: List<Path>) {
        val l = object : MixJobs.Listener {
            override fun jobsChanged(started: MixJobs.Job?, ended: MixJobs.Job?) {
                if (ended == null || ended.target != target) return
                MixJobs.listeners.remove(this)
                if (ended.cancelled || ended.problem != null) return
                if (files.all { it.isLinuxPath }) Mod69Bin.moveToBin(files, application)
                else application.say("The files were kept (no recycle bin on this storage)")
            }
        }
        MixJobs.listeners.add(l)
    }
}
