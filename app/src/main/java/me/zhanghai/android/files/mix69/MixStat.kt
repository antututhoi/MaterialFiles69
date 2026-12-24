package me.zhanghai.android.files.mix69

import android.os.Handler
import android.os.Looper
import java8.nio.file.FileVisitResult
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.SimpleFileVisitor
import java8.nio.file.attribute.BasicFileAttributes
import java.io.IOException
import java.util.concurrent.Executors

/** Counts folders, files and sizes in the background. */
class MixStat {
    @Volatile var folders = 0
    @Volatile var files = 0
    @Volatile var size = 0L
    @Volatile var stopped = false
    fun stop() {
        stopped = true
    }

    companion object {
        private val pool = Executors.newCachedThreadPool()
        private val main = Handler(Looper.getMainLooper())

        fun background(work: () -> Unit) {
            pool.execute { runCatching(work).onFailure { android.util.Log.w("Mix69", "background", it) } }
        }

        /** Runs [work] in the background and gives the result to [done] on the main thread (null = failed). */
        fun <T> load(work: () -> T, done: (T?) -> Unit) {
            pool.execute {
                val r = runCatching(work).onFailure { android.util.Log.w("Mix69", "load", it) }.getOrNull()
                main.post { done(r) }
            }
        }

        fun ui(f: () -> Unit) = main.post(f)

        /**
         * @param inner count what is inside the folders, not the folders themselves
         * @param update called on the main thread now and then, and at the end with true
         */
        fun count(paths: List<Path>, inner: Boolean = false, update: (MixStat, Boolean) -> Unit): MixStat {
            val s = MixStat()
            pool.execute {
                var last = System.currentTimeMillis()
                fun tick() {
                    val now = System.currentTimeMillis()
                    if (now - last > 250) {
                        last = now
                        main.post { if (!s.stopped) update(s, false) }
                    }
                }
                for (p in paths) {
                    runCatching {
                        Files.walkFileTree(p, object : SimpleFileVisitor<Path>() {
                            override fun preVisitDirectory(dir: Path, attributes: BasicFileAttributes): FileVisitResult {
                                if (!(inner && dir == p)) s.folders++
                                tick()
                                return if (s.stopped) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
                            }

                            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                                s.files++
                                s.size += attributes.size()
                                tick()
                                return if (s.stopped) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
                            }

                            override fun visitFileFailed(file: Path, e: IOException): FileVisitResult = FileVisitResult.CONTINUE
                            override fun postVisitDirectory(dir: Path, e: IOException?): FileVisitResult = FileVisitResult.CONTINUE
                        })
                    }
                    if (s.stopped) break
                }
                main.post { if (!s.stopped) update(s, true) }
            }
            return s
        }
    }
}
