package me.zhanghai.android.files.mix69

import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.isSupportedArchive

/** Small questions about file types. */
object FileKinds {
    fun isArchive(mime: MimeType) = mime.isSupportedArchive

    fun matches(wanted: List<MimeType>, f: FileItem): Boolean = wanted.isEmpty() || wanted.any { it.match(f.mimeType) }
}
