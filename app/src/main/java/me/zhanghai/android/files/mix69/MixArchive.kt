package me.zhanghai.android.files.mix69

import java8.nio.file.FileVisitResult
import java8.nio.file.Files
import java8.nio.file.Path
import java8.nio.file.SimpleFileVisitor
import java8.nio.file.attribute.BasicFileAttributes
import java.io.IOException
import me.zhanghai.android.files.provider.archive.createArchiveRootPath
import me.zhanghai.android.files.provider.archive.isArchivePath

/** "Inside Archive" of the search window. */
object MixArchive {
    private val types = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "jar", "cbz", "cbr", "epub")

    fun find(file: Path, query: MixQuery): List<Path> {
        if (file.isArchivePath) return emptyList()
        if (file.fileName?.toString()?.substringAfterLast('.', "")?.lowercase() !in types) return emptyList()
        val out = ArrayList<Path>()
        val inner = query.copy(content = false, insideArchive = false)
        runCatching {
            Files.walkFileTree(file.createArchiveRootPath(), object : SimpleFileVisitor<Path>() {
                override fun visitFile(f: Path, attributes: BasicFileAttributes): FileVisitResult {
                    if (inner.matches(f, attributes)) out.add(f)
                    return if (out.size > 200) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(f: Path, e: IOException): FileVisitResult = FileVisitResult.CONTINUE
            })
        }
        return out
    }
}
