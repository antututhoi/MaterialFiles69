/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filejob

import me.zhanghai.android.files.util.showToast
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Random

abstract class FileJob {
    val id = Random().nextInt()

    internal lateinit var service: FileJobService
        private set

    fun runOn(service: FileJobService) {
        this.service = service
        // 69 mod: numbers, speed and the "finished" message
        var problem: Throwable? = null
        me.zhanghai.android.files.mix69.MixJobs.begin(this)
        try {
            run()
            // TODO: Toast
        } catch (e: InterruptedIOException) {
            // TODO
            e.printStackTrace()
            problem = e
        } catch (e: Exception) {
            e.printStackTrace()
            service.showToast(e.toString())
            problem = e
        } finally {
            service.notificationManager.cancel(id)
            me.zhanghai.android.files.mix69.MixJobs.end(this, problem)
        }
    }

    @Throws(IOException::class)
    protected abstract fun run()
}
